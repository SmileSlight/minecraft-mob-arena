"""Generate independent Batch 2 progress/QA report and player review/integration README."""
from __future__ import annotations

import json
from pathlib import Path
import sys
from datetime import datetime

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from registry import BUILD_ROOT, BY_ID, HEROES, HUB_TABS, OUTPUT_ROOT, PRIMARY_HEROES


def generate_docs() -> None:
    ver = json.loads((BUILD_ROOT / "verification.json").read_text("utf8"))
    clr = json.loads((BUILD_ROOT / "clearance.json").read_text("utf8"))["heroes"]
    ver_map = {r["name"]: r for r in ver["rows"]}

    total_clips = sum(ver_map[h.id]["actions"] for h in HEROES)
    total_frames = sum(ver_map[h.id]["time_frames"] for h in HEROES)
    total_bones = sum(ver_map[h.id]["bones"] for h in HEROES)
    total_verts = sum(ver_map[h.id]["vertices"] for h in HEROES)
    worst_mat = max(ver_map[h.id]["worst_matrix"] for h in HEROES)
    worst_vtx = max(ver_map[h.id]["worst_vertex"] for h in HEROES)
    worst_crv = max(ver_map[h.id]["worst_curve"] for h in HEROES)
    pass_count = sum(1 for h in HEROES if clr[h.id]["status"] == "PASS")
    now_str = datetime.now().strftime("%Y-%m-%d %H:%M")

    # Build per-hero table rows
    rows_md = []
    for h in HEROES:
        v = ver_map[h.id]
        c = clr[h.id]
        folder = OUTPUT_ROOT / h.folder
        stem = "EnderDragonGrounded-Reel" if h.id == "ender_dragon_grounded" else f"{h.folder}-Reel"
        blend_name = "EnderDragonGrounded.blend" if h.id == "ender_dragon_grounded" else f"{h.folder}.blend"
        has_html = (folder / "MobArena-Motion.html").exists()
        has_blend = (folder / blend_name).exists()
        has_mp4 = (folder / f"{stem}.mp4").exists()
        has_jpg = (folder / f"{stem}.jpg").exists()
        mp4_mb = (folder / f"{stem}.mp4").stat().st_size / (1024 * 1024) if has_mp4 else 0.0
        deliverables = "/".join(
            tag for ok, tag in ((has_blend, "blend"), (has_html, "HTML"), (has_mp4, f"MP4({mp4_mb:.1f}M)"), (has_jpg, "JPG")) if ok
        )
        rows_md.append(
            f"| {h.index:02d} | `{h.id}` | {h.name} | {h.kicker} | {v['bones']} | {v['actions']} | {v['time_frames']} | "
            f"`{v['worst_vertex']:.2e}` | {c['status']} ({c['max_floor_sink_px']:.2f}px) | {deliverables} | 待玩家审阅验收 |"
        )

    progress_doc = f"""# MobArena 动作重构 · 第二批（24 名英雄 / 25 套骨骼）进度与验收审计报告

> 更新时间：{now_str}<br>
> Blender 烘焙与回读环境：`Blender {ver['summary'].get('blender', '4.5.18 LTS')}`（40 FPS）<br>
> 独立代码目录：`fullmod/art/motion_lab/batch2/`<br>
> 独立构建目录：`target/motionlab/batch2/`<br>
> 独立审阅输出：`../outputs/MobArena-Motion/Batch2/`

---

## 一、总体交付汇总

| 指标 | 结果 | 说明 |
| :--- | :---: | :--- |
| 专属英雄数量 | **24 / 24 名** | 全部完成（含末影龙翱翔/栖落双形态共 **25 套**独立 `.blend` 与动作库） |
| 原创动作总数 | **{total_clips} 段** | 每套骨骼 20–24 段原创定制动作，含待机/战备/检视、多档步态/转向/攀壁/潜石、普攻交替/暴击/被动、QWER 及变招/蓄力/取消、受击/眩晕/阵亡/复生/回城/挑衅 |
| 总烘焙帧数 | **{total_frames:,} 帧** | 统一 40 FPS，每段均含精确发力帧标记与阶段中文节拍标签 |
| 总骨骼 / 顶点数 | **{total_bones:,} 骨 / {total_verts:,} 顶点** | 刚性蒙皮权重 + `Costume` 逐角颜色属性 + 程序化 3D 技能实体与特效骨 (`fx_*`) |
| Blender 回读校验 | **{ver['summary']['passed']} / {len(HEROES)}** | 矩阵最大误差 `{worst_mat:.2e}`、曲线 `{worst_crv:.2e}`、顶点 `{worst_vtx:.2e}` |
| 穿模与衔接校验 | **{pass_count} / {len(HEROES)}** | 各英雄的检查记录见 `target/motionlab/batch2/clearance.json` |

---

## 二、24 名英雄（25 套骨骼）逐项进度与验证表

| 编号 | Rig ID | 英雄名 | 定位与运动特征 | 骨骼数 | 动作数 | 总帧数 | Blender 顶点最差误差 | 地面/循环校验 | 交付产物 | 验收状态 |
| :---: | :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :--- | :--- |
{chr(10).join(rows_md)}

---

## 三、非人形物种专项运动学说明（杜绝人形套用）

1. **双体骑乘系（`spider_jockey`、`skeleton_horse_rider`）**：
   - `spider_jockey`：八足独立三脚架步态与 44° 贴墙攀升与上半身骨骼弓手解耦；拉弓手与弓弦满足真实搭箭几何，蜘蛛同步响应蹲伏、腾跃留网与人立锚定。
   - `skeleton_horse_rider`：战马两连杆马蹄 IK 严格区分四拍慢步、二拍对角快步、三拍含悬空相奔袭、左右压弯倾转与高抬前蹄人立，同步带动脚镫起伏、披风滞后与长矛 IK（含投掷飞矛 `fx_spear` 与蓄力/勒缰取消）。
2. **四足巨兽与敏捷兽系（`camel_husk`、`hoglin`、`zoglin`、`killer_rabbit`、`panda`、`ravager`、`zombie_horse`）**：
   - `camel_husk` 采用骆驼独有的**同侧前后腿同步踱步**（与马类对角快步严格区分），含折返双后蹄蹬踏与沙帐护驾；`zombie_horse` 采用轻捷对角快步与莉莉娅式跃踏。
   - `hoglin` / `zoglin` / `ravager` 分别差异化表现赤牙过肩挑摔与开山冲、僵尸化高频抽搐嗅血与疯魔二连扑、劫掠兽标志性伸缩攻城颈与双角上挑。
   - `killer_rabbit` 具备乖巧动耳伪装与高爆发兔跃、派克式 X 字双爪交斩、奎因式蹬脸后空翻与赤瞳处决。
   - `panda` 采用熊类侧序步态、瑟提式左右重拳与豪劲真伤崩拳、拉莫斯式贴地翻滚（含凸包地面防穿模）与古拉加斯式仰卧醉嘲讽、嘉文式六柱翠竹困龙阵。
3. **双态末影龙与翼行系（`ender_dragon`、`ender_dragon_grounded`、`bee`、`phantom`）**：
   - `ender_dragon` 完整交付**翱翔态（23 段）+ 栖落态（23 段）共 46 段动作**与两份独立 `.blend`，并在同一专版审阅页内支持一键 `#dragon` 实时切换形态；含末影水晶双柱升起、紫酸龙息火球、13 格裂界光束扫射、天陨俯冲与振翼升天。
   - `bee` 实现双对翅错相 8 字悬停、后足花粉篮跟随腹节卷曲、180° 转身女王尾针与 3 只护巢工蜂；`phantom` 实现蝠鲼式翼尖波浪、穿云爬升、催眠星尘与超音速侧滚空袭。
4. **悬浮、水生与多首系（`ghast`、`guardian`、`elder_guardian`、`wither`、`zombie_nautilus`）**：
   - `ghast` 九根三节触须独立波浪传播，鲜明反差闭目垂泪与骤睁血瞳张口，含三声长恸架炮/三连射/取消及拍回眩晕。
   - `guardian` / `elder_guardian` 具备 12 根独立伸缩尖刺、追踪虹膜与体量差异化的尾推/胸鳍游动，含三段折光、神殿四柱礁牢与沧溟漩眼。
   - `wither` 三颗独立头颅错相巡视、七节脊骨尾与星核鼓胀，区分单发黑颅与葬魂曲三首齐射及焦骨护障。
   - `zombie_nautilus` 表现头足类慢吸快喷推进、六条三节触须协作抛收深海夺命铁锚 (`fx_anchor`/`fx_chain`)、珠母摇篮与高压逆流阀。
5. **弹性方块与精密甲壳系（`slime`、`magma_cube`、`shulker`）**：
   - `slime` 遵循严格恒容挤压拉伸与内核/气泡滞后、橡胶掌拉伸、奇趣弹床与五裂大坠击。
   - `magma_cube` 与史莱姆**完全区分**：采用五层刚性玄武岩板垂直手风琴分层、三连熔岩跃、赤流火线、火山口爆发及被动三只小熔核裂生重组。
   - `shulker` 严格机械感：上壳 0°→90° 精准旋升、侧护甲划水/护盾、同心甲严丝合缝闭合与重力井塌缩。
6. **八足节肢与分节虫系（`spider`、`cave_spider`、`endermite`、`silverfish`）**：
   - `spider` / `cave_spider` 采用八足三脚架 IK、贴墙攀爬、蜕壳假身、神经高频碎步与双幼蛛孵化，阵亡为标志性翻身蜷足。
   - `endermite` / `silverfish` 采用七节切线等长链求解与十足 IK，分别定制凯隐式钻躯寄生/附着/破体空翻与雷克塞式潜石伪装/破土沉默/双端暗道。

---

## 四、待玩家验收项清单

- [ ] 打开统一入口 `../outputs/MobArena-Motion/Batch2/MobArena-Motion.html`，浏览三大分组（`01 骑乘与四足`、`02 翼行与悬浮`、`03 弹性与多足`）并点击左侧蓝色卡片进入任意英雄专版。
- [ ] 在重点英雄专版（尤其是 `末影龙` 翱翔/栖落切换、`蜘蛛骑士`、`骷髅马骑兵`、`熊猫`、`岩浆怪`、`潜影贝`、`恶魂`、`凋零`、`僵尸鹦鹉螺`）测试慢放 (`¼×`/`½×`)、逐帧 (`←`/`→`)、骨骼显示 (`B`)、技能效果详情 (`D`) 与姿态编辑 (`P`)。
- [ ] 对需要微调姿态或节奏的动作，在页面内使用「摆姿势」或「＋ 批注」导出 JSON 反馈；导出的文件不会自动改写游戏资源。
"""

    readme_doc = f"""# MobArena · 第二批 24 名英雄动作审阅中心

本目录包含第二批全部 **24 名专属英雄（25 套完整骨骼，含末影龙翱翔/栖落双形态，共 {total_clips} 段原创动作、{total_frames:,} 帧 @ 40 FPS）** 的离线审阅稿、可编辑 Blender 4.5 工程、40 FPS MP4 演示视频与高清关键帧展示图。

---

## 一、统一审阅入口（推荐从这里开始）

- **第二批总览入口**：直接用最新版 Edge 或 Chrome 打开本目录下的 **`MobArena-Motion.html`**（完全离线，无需联网与服务器）。
  - 顶部三大分组页签：`01 骑乘与四足（9 位）`、`02 翼行与悬浮（8 位，含末影龙双态切换）`、`03 弹性与多足（7 位）`。
  - 选中任意英雄后，点击左侧栏顶部高亮按钮 **`进入「xxx专版」`**，即可直达该英雄完整的 20–24 段专版动作审阅室；在专版中点击左上 **`第二批总览`** 可随时返回。
- **单英雄独立文件夹**（24 个子目录，如 `EnderDragon/`、`Panda/`、`SpiderJockey/` 等）：
  - `MobArena-Motion.html`：单英雄完整动作库审阅页（内置 `.blend` 一键下载、分类动作列表、时间轴发力帧与节拍标记、技能详情 `D`、骨骼显示 `B`、鼠标 IK 摆姿势 `P`、局部骨骼固定、批注保存与 JSON 导出、视频录制）。
  - `<Hero>.blend`：可直接用 Blender 4.5 LTS 打开编辑的原始骨架与 NLA 动作工程（`EnderDragon/` 同时包含 `EnderDragon.blend` 与 `EnderDragonGrounded.blend`）。
  - `<Hero>-Reel.mp4`：1600×900 40 FPS 全动作演示视频。
  - `<Hero>-Reel.jpg`：高清 16 宫格关键帧展示图（方便快速横向验收）。

---

## 二、审阅室快捷键速查

| 快捷键 | 功能 |
| :---: | :--- |
| `空格` | 播放 / 暂停 |
| `←` / `→` | 上一帧 / 下一帧（40 FPS 逐帧审阅） |
| `↑` / `↓` | 专版内切换上一段 / 下一段动作 |
| `I / M / A / 1-4` | 快速切换 待机 / 移动 / 普攻 / Q / W / E / R |
| `R` / `L` | 切换单次或循环播放 / 全部动作顺序连播 |
| `D` | 切换技能简述与完整实时数据 |
| `B` | 显示 / 隐藏三维骨骼连线与关节点 |
| `P` | 进入 / 退出鼠标 IK 摆姿势与局部骨骼固定模式 |

---

## 三、24 名英雄交付目录一览

| 编号 | 目录 | 英雄 | 动作数 | 关键帧与视频 | 验收状态 |
| :---: | :--- | :--- | :---: | :--- | :--- |
""" + "\n".join(
        f"| {h.index:02d} | `{h.folder}/` | {h.name}（`{h.id}`） | {ver_map[h.id]['actions']} 段"
        + (f" + 栖落 {ver_map['ender_dragon_grounded']['actions']} 段" if h.id == "ender_dragon" else "")
        + f" | `{h.folder}-Reel.mp4` / `.jpg` | 见构建报告 |"
        for h in PRIMARY_HEROES
    ) + f"""

---

## 四、重新生成与导入

在仓库根目录使用安装了 bpy 4.5.18 的 Python 3.11。以下命令以蜜蜂为例，输出独立审阅页和演示视频。

```powershell
python -B fullmod/art/motion_lab/batch2/pipeline.py all bee --no-hub
python -B fullmod/art/motion_lab/batch2/batch2_reel.py bee
```

全英雄审阅页的合并步骤见 `fullmod/art/motion_lab/combined/README.md`。游戏资源另外按 `fullmod/art/README.md` 的流程导出。
"""

    (BUILD_ROOT / "BATCH2_PROGRESS.zh-CN.md").write_text(progress_doc, encoding="utf8")
    (OUTPUT_ROOT / "README.md").write_text(readme_doc, encoding="utf8")
    print("[DOCS] Wrote target/motionlab/batch2/BATCH2_PROGRESS.zh-CN.md and Batch2/README.md", flush=True)


if __name__ == "__main__":
    generate_docs()
