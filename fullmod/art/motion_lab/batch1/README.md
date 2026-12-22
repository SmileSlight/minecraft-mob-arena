# 第一批英雄动作审阅稿

这套工具单独写入 target/motionlab/batch1。根据项目内英雄资产和技能说明生成审阅所需的 Blender 工程、网页、视频与帧图。游戏资源的导出步骤见[美术资源说明](../../README.md)。

本次构建包含 26 名完整重构英雄和骷髅的 Q、E、R 局部调整。共 27 个角色、698 段动作、46,152 个源帧。骷髅其余 23 段沿用已验收的骨骼轨道。掠夺者不在构建名册内。

## 构建与复查

在仓库根目录运行。使用 Python 3.11，按[基础审阅稿说明](../README.md)准备 Three.js、浏览器测试工具和 `target/motionlab/skeleton-v2/raw/skeleton.json`。两批的 `pipeline.py` 都优先使用仓库内的 `target/v15/bpy/Scripts/python.exe`，找不到时使用当前解释器。请在执行烘焙的环境中安装 `bpy==4.5.18`。

手册可选。若需要名册里的动作参考链接，把手册放在 `target/motionlab/MobArena-52英雄动画参考手册_LoL动作映射.md`，或给 `publish.py` 传入 `--manual <文件路径>`。没有手册时仍保留原编号。

~~~powershell
$lab = 'fullmod/art/motion_lab/batch1'
$env:PYTHONUTF8 = '1'
python -B "$lab/pipeline.py" --jobs 3 --render
python -B "$lab/verify_clearance.py" --final --rate 2 --check
python -B "$lab/check_studio.py" --all
python -B "$lab/check_media.py"
python -B "$lab/publish.py"
python -B "$lab/check_gallery.py"
~~~

- pipeline.py 按文件修改时间复用产物，按需指定英雄 ID。共享模板或基础资产变化后，用 build.py 的 author、bake、check、web 子命令依次重建。视频通过 reel.py --all 重新渲染。
- verify_clearance.py 的 0.45 模型像素提示与 1.25 模型像素严重项用于筛查重点穿插。某些武器双手握持区设有接触豁免。现有骷髅复生的两处肩袖接触在最终报告中保留。工程的动画回读、网页交互、视频帧数和碰撞采样结果位于 target/motionlab/batch1/qa。
- publish.py --copy --zip 会更新 ../outputs/MobArena-Motion/Batch1 内本批文件，另附带独立 ZIP。生成的 README.md 列出每人的动作数、骨骼数、源帧数、重点动作和文件链接。Windows 快捷方式使用父目录的 windows_app.ps1 生成，路径仅适用于本机。便携版从 MobArena-Motion.html 打开。
- 首页面板及每个英雄的批注和姿势分开保存。需要回写用户导出的 JSON 时，以本批 final 数据为基准，生成新的 Blender 工程。

~~~powershell
python -B "$lab/pose_to_blend_batch1.py" '动作与批注.json'
~~~

展台上的舞台距离、慢放时间、演示用攻击轨迹不应直接用于对局判定。
