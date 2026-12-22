"""Assemble first-wave review files and their report. Do not touch other editions."""
from pathlib import Path
import json, sys, shutil, argparse
from zipfile import ZipFile, ZIP_STORED
from gallery import REVIEW, build, read, MANUAL, OUT, ROOT, HEROES
from batch1.archer import SOURCE
from batch1.roster import REPO

def release(manual):
    cards=build(manual)
    q=OUT/'qa'
    movies=read(q/'movies.json')
    original=read(SOURCE)
    sk=read(OUT/'raw/skeleton.json')
    assert [a['id'] for a,b in zip(original['clips'],sk['clips']) if a['tracks']!=b['tracks']]==['q','e','r']
    assert set(movies)==set(HEROES)
    count=sum(c['count'] for c in cards)
    duration=sum(movies.values())/30
    lines=[
        '# MobArena 动作审阅室 · 第一批','',
        f'[打开英雄名册](MobArena-Motion.html)　·　{len(cards)} 位英雄　·　{count} 段动作　·　{sum(c["frames"] for c in cards):,} 个源帧','',
        '26 位英雄完整重构。骷髅射手只调整 Q 回旋骨镖、E 游侠滑步连珠和 R 推进破甲骨箭雨。掠夺者沿用已验收版本，未纳入本批。','',
        '## 审阅方法','',
        '1. 用 Edge 或 Chrome 打开名册。左侧可以按英雄、武器或技能搜索，方向键切换英雄。点击 A、Q、W、E、R 图标可循环预览该段，点击「从头播放」看整套动作。视频自身不含音轨。',
        '2. 点击「进入审阅室」打开选中的技能。按 D 切换技能简述和详细数据。可在动作列表搜索技能键查看变招、取消和衔接动作。需要检查快速动作时，用时间轴逐帧观察。',
        '3. 按 P 摆姿势。拖手脚带动四肢，按住右键转视角，滚轮缩放。拖动后松开会保存关键帧。待机可以将一帧「设为基础姿势」，保留呼吸和摆动。',
        '4. 握姿调整后使用「固定」或「自定义组合」，只在该动作内固定选中的关节。投掷动作应保留弹体和飞行部件的自由度。',
        '5. 「标为已看」只记录个人进度。批注和姿势按英雄独立保存。换电脑、浏览器或移动文件夹前，请在各自的单人页导出动作与批注 JSON。改动需交回制作端，页面不会覆盖原始 Blender 工程。','',
        '## 动作范围','',
        '手册序号沿用《MobArena-52英雄动画参考手册_LoL动作映射》。英雄名打开 3D 审阅页，重点动作链接直达对应技能。每人有一套独立绑定和动作库，基础步态包含减速、常速和高速。','',
        '| 手册 | 英雄 | 武器 | 重点动作 | 动作数 | 骨骼数 | 帧数 | 文件 |',
        '| --- | --- | --- | --- | ---: | ---: | ---: | --- |']
    checks=[]
    for c in cards:
        h=c['id']
        bm,cl,ui=[read(q/f'{p}_{h}.json') for p in ('bake','clearance','view')]
        assert bm['actions']==len(ui['chapters'])==len(cl['clips'])
        assert bm['time_frames']==bm['evaluated_frames']
        assert movies[h]==ui['frames'] and cl['rate']>=2 and cl['severe']==0 and cl['stage']=='final'
        assert cl['review']==0 or h=='skeleton'
        keys=set(ui['chapters'])
        assert {'idle','move','sprint','walk','attack','q','w','e','r','death','recall'}<=keys
        checks.append(dict(hero=h,bake=bm,decoded=movies[h],checks=cl['samples'],review=cl['issues']))
        s=next(s for s in c['skills'] if s['id']==c['hot'])
        files=f'[视频]({h}/Review.mp4) · [帧图]({h}/Sheet.jpg) · [工程]({h}/{h}.blend)'
        title=f'[{c["name"]}]({h}/MobArena-Motion.html)'
        focus=f'[{s["key"]} {s["name"]}]({h}/MobArena-Motion.html#action/{s["id"]})'
        lines.append(f'| {c["no"]} | {title} | {c["weapon"]} | {focus} | {c["count"]} | {c["joints"]} | {c["frames"]} | {files} |')
    lines += ['','## 验证与限制','',
        f'- Blender 4.5.18 LTS 按 40 FPS 烘焙，重新打开 27 个工程，逐帧检查绑定、骨骼矩阵、网格和动画曲线。检查了 {sum(r["bake"]["bone_matrices"] for r in checks):,} 个骨骼矩阵。骷髅另 23 段骨骼轨道与验收稿一致。',
        f'- 27 个单人审阅页的 {count} 段动作均通过点击、名称、技能简述和详细说明检查。所有 1280 × 720、30 FPS 视频完整解码，共 {sum(movies.values()):,} 帧，约 {int(duration//60)} 分 {round(duration%60)} 秒。',
        f'- 对主要肢体、手持物和地面做了 {sum(a["checks"] for a in checks):,} 次姿势采样。覆盖帧间插值，未检出达到 1.25 模型像素的严重穿插。保留骷髅原复生动作两处肩袖与头部的轻触，第 35 帧约 0.53、第 40.5 帧约 0.78 模型像素。自动检查未穷举全部饰件和观察角度。',
        '- 特效和道具用于表现出手、接触、释放、取消与收势。长距离位移和飞行按展台压缩，个别短动作在视频中慢放，实际战斗效果与数值以技能说明和游戏端为准。手册链接供对照，不包含外部模型或动画文件。',
        '- 交付为动作审阅稿，未替换游戏内动画、改动玩法或启动双端。逐个英雄的美术验收仍待完成。','']
    (REVIEW/'README.md').write_text('\n'.join(lines),'utf-8-sig')
    (OUT/'qa'/'summary.json').write_text(json.dumps(checks,ensure_ascii=False,indent=2),'utf8')
    return [Path('MobArena-Motion.html'),Path('README.md')]+[Path(h)/file for h in HEROES for file in ('Cover.jpg','Sheet.jpg','Review.mp4',h+'.blend','MobArena-Motion.html')]

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--manual',type=Path,default=MANUAL)
    parser.add_argument('--copy',action='store_true')
    parser.add_argument('--zip',action='store_true')
    args=parser.parse_args()
    files=release(args.manual)
    dest=REPO.parent/'outputs/MobArena-Motion/Batch1'
    if args.copy:
        for rel in files:
            src,final=REVIEW/rel,dest/rel
            final.parent.mkdir(exist_ok=True,parents=True)
            if final.is_symlink() or not final.resolve().is_relative_to(dest.resolve()):
                raise ValueError(final)
            shutil.copy2(src,final)
            assert final.stat().st_size==src.stat().st_size
        print('Published',len(files),'files to',dest)
    if args.zip:
        path=dest.parent/'Batch1'/'MobArena-Motion-Batch1.zip'
        path.parent.mkdir(exist_ok=True,parents=True)
        with ZipFile(path,'w',compression=ZIP_STORED) as archive:
            for rel in files:archive.write(REVIEW/rel,Path('Batch1')/rel)
        with ZipFile(path) as z:assert len(z.infolist())==len(files)
        print('Packaged',len(files),'files in',path)
