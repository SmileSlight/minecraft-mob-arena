"""Assemble both completed editions into one offline studio. Originals stay in place."""
from __future__ import annotations
import argparse, base64, gzip, json, re, shutil, sys
from pathlib import Path
from zipfile import ZipFile, ZIP_STORED
HERE=Path(__file__).resolve().parent
LAB=HERE.parent
sys.path.insert(0,str(LAB))
from batch1.roster import HEROES as FIRST, REPO
from batch1.gallery import MANUAL, HIGHLIGHTS, FIRST_NUMBERS, references
from batch1.viewer import portrait, _attack, _patch
from batch2.registry import RIG_IDS as SECOND, BY_ID
from compose import DATA, MOVES
from combined.icons import ATTACK, icon
OUT=REPO/'target/motionlab/combined'
STAGE=OUT/'studio'
PUBLIC=REPO.parent/'outputs/MobArena-Motion'
MAIN='MobArena-Motion.html'
DRAGON='ender_dragon'
LAND='ender_dragon_grounded'
RIGS=(*FIRST,'pillager',*SECOND)
HEROES=tuple(h for h in RIGS if h!=LAND)
assert len(set(HEROES))==len(HEROES)==52 and set(HEROES)==set(DATA)
def base(h):return h.removesuffix('_grounded')
def read(p):return p.read_text('utf-8-sig')
def write(p,s):
    p.parent.mkdir(exist_ok=True,parents=True)
    p.write_text(s,'utf8',newline='\n')
def jsonstr(d):return json.dumps(d,ensure_ascii=False,allow_nan=False,separators=(',',':')).replace('</','<\\/')
def folder(h):
    if h in FIRST:return PUBLIC/'Batch1'/h
    if h in SECOND:return PUBLIC/'Batch2'/BY_ID[h].folder
    if h=='pillager':return PUBLIC/'Pillager'
    raise KeyError(h)
def bundles(html):
    encoded,_=json.JSONDecoder().raw_decode(html.split('BUNDLES=',1)[1])
    return {k:json.loads(gzip.decompress(base64.b64decode(b))) for k,b in encoded.items()}
def actors():
    all_rigs={}
    for h in HEROES:
        data=bundles(read(folder(h)/MAIN))
        if set(data)!=({h,LAND} if h==DRAGON else {h}):raise ValueError(h)
        for k,d in data.items():
            clips=d['clips']
            assert k==d['id'] and [c['id'] for c in clips[:7]]==MOVES
            assert len({c['id'] for c in clips})==len(clips)
            assert all(c['fps']==40 for c in clips)
            for i,c in enumerate(clips[3:7],1):
                assert DATA[h]['skills'][c['skillId']]['slot']==i and c['effect']['description'],(k,i)
            if k in ATTACK:clips[2]['icon']=icon(k)
            if h==DRAGON:clips[5]['name']=clips[5]['effect']['name']
            all_rigs[k]=d
    assert set(all_rigs)==set(RIGS)
    return all_rigs

def source_media(h):
    directory=folder(h)
    if h in FIRST:
        return [directory/f for f in ('Cover.jpg','Review.mp4','Sheet.jpg',h+'.blend')]
    stem='Pillager' if h=='pillager' else BY_ID[h].folder+('Grounded' if h==LAND else '')
    return [OUT/'covers'/f'{h}.jpg',directory/(stem+'-Reel.mp4'),directory/(stem+'-Reel.jpg'),
        directory/('pillager.blend' if h=='pillager' else stem+'.blend')]

def media_names(h):
    p='Grounded-' if h==LAND else ''
    return [p+'Cover.jpg',p+'Review.mp4',p+'Sheet.jpg',h+'.blend']

def sync(src,target):
    if not src.is_file() or src.stat().st_size==0:raise ValueError(src)
    target.parent.mkdir(parents=True,exist_ok=True)
    if target.is_symlink():raise ValueError(target)
    if target.is_file() and src.stat().st_mtime_ns==target.stat().st_mtime_ns and src.stat().st_size==target.stat().st_size:return
    tmp=target.with_suffix(target.suffix+'.publishing')
    shutil.copy2(src,tmp)
    if tmp.stat().st_size!=src.stat().st_size:raise IOError(src)
    tmp.replace(target)

def studio(h):
    html=read(folder(h)/MAIN)
    link=re.search(r'<a id="switchStudio".*?</a>',html,re.S).group(0)
    back=(f'<a id="switchStudio" class="studioLink" href="../../{MAIN}#{h}">'
          +link.split('>',1)[1].split('切换英雄')[0].split('第二批总览')[0]
          +'切换英雄<span>52 位</span></a>')
    html=_patch(html,link,back)
    if h not in FIRST:
        filters=('<div id="motionFilter"><select id="motionGroup" aria-label="分类筛选"><option value="">全部动作</option></select>'
                 '<input type="search" id="motionSearch" placeholder="搜索动作或技能键" aria-label="搜索动作或技能键" autocomplete="off">'
                 '<button id="clearFilter" title="清除筛选" aria-label="清除筛选" disabled>×</button></div>')
        for start,end in [
          (back,back+filters),
          ('</style>',read(LAB/'batch1/viewer_filter.css')+'\n</style>'),
          (' function makeList(){',read(LAB/'batch1/viewer_filter.js')+'\n function makeList(){'),
          ('if(source!==data)makeList();', "if(source!==data){makeList();query.value='';prepareFilter()}"),
          ('if(rows[which])rows[which].prepend','applyFilter();if(rows[which])rows[which].prepend'),
          ('if(editor.active||!rows[which]||!list.clientHeight)','if(editor.active||!rows[which]||rows[which].hidden||!list.clientHeight)'),
          ('open(order[(order.indexOf(which)+by+order.length)%order.length])','const at=order.indexOf(which);open(at<0?order[by>0?0:order.length-1]:order[(at+by+order.length)%order.length])'),
          ("if(cycling){t=0;play(true);aside.classList.remove('show')}","if(cycling){if(!order.includes(which))open(order[0]);t=0;play(true);aside.classList.remove('show')}else applyFilter()"),
          ('build();select(i,true);',"""if(!clip&&(route==='action'||route==='grounded')){
             const chosen=data.clips.findIndex(c=>c.id===requested);if(chosen>=0)i=chosen
           }
           $('switchStudio').href='../../MobArena-Motion.html#'+key;
           build();select(i,true);"""),
          ("load(studioHero||(Object.hasOwn(CATALOG,first)?first:'skeleton')).then", "load(route==='grounded'&&studioHero==='ender_dragon'?'ender_dragon_grounded':studioHero).then"),
        ]:html=_patch(html,start,end)
        html=html.replace('动作审阅室 | MobArena 第二批','动作审阅室 | MobArena')
    if h in ATTACK:
        mapping={k:icon(k) for k in ATTACK if base(k)==h}
        tweak="dt.clips[2].icon="+jsonstr(mapping)+"[id];"
        if h==DRAGON:tweak+="dt.clips[5].name=dt.clips[5].effect.name;"
        html=_patch(html,'const dt=await readHero(id);','const dt=await readHero(id);'+tweak)
    return html

def assemble_pages(root):
    for h in HEROES:
        write(root/'Heroes'/h/MAIN,studio(h))
    for h in RIGS:
        for src,name in zip(source_media(h),media_names(h)):
            sync(src,root/'Heroes'/base(h)/name)
    sync(folder('pillager')/'Pillager-Scatter.mp4',root/'Heroes/pillager/Pillager-Scatter.mp4')

def manual_data(path):
    numbers={**FIRST_NUMBERS, 'pillager':2, **{h:BY_ID[h].index for h in SECOND if h!=LAND}}
    refs=references(path,numbers)
    assert set(refs)==set(HEROES) and sorted(int(row[0]) for row in refs.values())==list(range(1,53))
    return refs

def card(h,actor,refs):
    src=base(h)
    no,links=refs[src]
    folder=OUT.parent/'batch1' if h in FIRST else OUT
    times=json.loads(read(folder/'qa'/f'view_{h}.json'))['chapters']
    clips=actor['clips']
    assert set(times)=={c['id'] for c in clips},(h,set(times)^{c['id'] for c in clips})
    skill_data=[]
    for c in clips[:7]:
        key=c['id']
        mark={'attack':'A','move':'M','idle':'I'}.get(key,key.upper())
        icon=c.get('icon') or (_attack(src) if key=='attack' else '')
        desc=c.get('effect',{}).get('summary',actor['basic'] if key=='attack' else actor['passive']['summary'])
        assert len(times[key])==2 and times[key][1]>times[key][0]
        skill_data.append(dict(id=key,key=mark,name=c['name'],icon=icon,desc=desc,cue=c.get('cue',''),sec=times[key]))
    w=DATA[src]['weapon']
    kind='近战' if h==LAND else '远程' if h==DRAGON or w['mode']=='ranged' else '近战'
    return dict(id=h,base=src,name=actor['name'],no=no,refs=links,weapon=actor['basic'].split(' · ')[0] if src==DRAGON else w['name'],
        portrait=portrait(src),kind=kind,hot=HIGHLIGHTS.get(h,'r'),skills=skill_data,passive=actor['passive']['name'],
        count=len(clips),joints=len(actor['bones']),frames=sum(c['frames'] for c in clips),
        group='第一批' if h in FIRST else '第二批' if h in SECOND else '已验收',
        words=' '.join(c['name'] for c in clips),files=media_names(h),fps=30 if h in FIRST else 40,
        actions=[dict(id=c['id'],name=c['name'],sec=times[c['id']],cue=c.get('cue','')) for c in clips])


def gallery(root,rows):
    template=read(LAB/'batch1/gallery.html').split('<script>')[0]
    for a,b in [
        ('第一批动作审阅室','全英雄动作审阅室'),
        ('</style>',read(HERE/'gallery.css')+'\n</style>'),
        ('<input type="search" id="find"','<div class="search"><input type="search" id="find"'),
        ('<nav id="filters">','<select id="edition" aria-label="按来源筛选"><option value="">全部来源</option><option>第一批</option><option>第二批</option><option value="已验收">掠夺者</option></select></div><nav id="filters">'),
        ('<button id="mark">','<button id="form" hidden>切换栖落</button><button id="mark">'),
        ('<a class="enter" id="open">进入审阅室','<a id="compare">3D 对照</a><a class="enter" id="open">进入审阅室'),
        ('<div class="skills"', '<div class="transport"><select id="jump" aria-label="选择动作"></select><button id="again">循环本段</button><button id="full">从头播放</button><span>选择下方图标可循环预览</span></div>\n<div class="skills"'),
        ('<button id="full">从头播放</button><span class="foot">点击技能循环预览</span>','<a id="extra" href="Heroes/pillager/Pillager-Scatter.mp4" target="_blank" hidden>三联箭特写 ↗</a>')
    ]:template=_patch(template,a,b)
    code=read(HERE/'gallery.js').replace('%%HEROES%%',jsonstr(sorted(rows,key=lambda r:r['no'])))
    write(root/MAIN,template+'<script>\n'+code+'\n</script></html>')

def gallery_data(items,manual):
    refs=manual_data(manual)
    rows=[card(k,items[k],refs) for k in RIGS]
    write(OUT/'cards.json',jsonstr(rows))
    return rows


def document(root,rows):
    n=sum(x['count'] for x in rows)
    frames=sum(x['frames'] for x in rows)
    total=sum(max(s['sec'][1] for s in row['actions']) for row in rows)
    text=[
        '# MobArena · 全英雄动作审阅室','',
        '[浏览名册与视频](MobArena-Motion.html)　·　[直接进入 3D 对照](Compare.html)','',
        f'本版包含 52 位英雄、53 套骨架、{n:,} 段动作和 {frames:,} 个源帧。动作和 Blender 工程为 40 FPS。整套主视频约 {int(total//60)} 分 {round(total%60)} 秒，保留原片的 30 或 40 FPS。','',
        '## 使用','',
        '- 在名册中按名称、武器、技能或手册序号查找英雄。选择 I、M、A、Q、W、E、R 或下拉框中的任何动作，点击「循环本段」检查细节。点击「从头播放」看整套视频。',
        '- 「3D 对照」可在相同视角下横向比较不同英雄。左侧切换英雄，按 1 至 4 选择技能，用「全部动作」切换变招和特殊状态。可使用正面、侧面和 56° 俯视。末影龙共用一个名册位置，可分别切换翱翔和栖落，两个形态单独标记进度。',
        '- 「进入审阅室」打开选中的动作。D 查看技能数据，空格暂停，左右方向键逐帧，B 显示骨骼，P 拖动骨骼摆姿势。「自定义组合」只固定当前动作中的指定部位。右上角导出动作与批注 JSON。',
        '- 单人页沿用各自原稿的导出格式。对照页使用独立存档，适合在一个 JSON 中带走多名英雄的调整。两种页面不会相互覆盖记录。换浏览器或移动目录前分别导出 JSON。旧单人页的批注若未自动显示，在原页导出后到对应的合并版单人页导入。',
        '- 末影龙双形态使用客户端的原始三角网格和贴图。每个形态有 32 根模型骨骼、1 个编辑根节点和 8 个特效节点。旧版文字批注沿用，旧版骨骼姿势另存，避免误用旧支点。','',
        '- 已验收的掠夺者保留原有 32 段动作及三联箭特写。骷髅用第一批的 Q、E、R 局部修订版。原复生动作仍有两处轻微肩袖接触。演示台会压缩部分飞行和位移距离。','',
        '## 完整名册','',
        '第一批 27 位、第二批 24 位，另有掠夺者。末影龙按两套工程列出。各英雄及动作 ID 沿用原稿。','',
        '| 序号 | 英雄审阅室 | 来源 | 动作 | 骨骼 | 帧 | 资源 |',
        '| --- | --- | --- | ---: | ---: | ---: | --- |']
    for r in sorted(rows,key=lambda x:x['no']):
        h=r['id'];folder='Heroes/'+base(h)+'/'
        _,video,sheet,blend=r['files']
        title='末影龙 · 翱翔' if h==DRAGON else r['name']
        link=folder+MAIN+('#grounded/idle' if h==LAND else '#action/idle')
        extras=f'[对照](Compare.html#{h}/idle) · [视频]({folder}{video}) · [帧图]({folder}{sheet}) · [工程]({folder}{blend})'
        if h=='pillager':extras+=' · [三联箭](Heroes/pillager/Pillager-Scatter.mp4)'
        text.append(f'| {r["no"]} | [{title}]({link}) | {r["group"]} | {r["count"]} | {r["joints"]} | {r["frames"]} | {extras} |')
    text+=['','本目录为可视化审阅产物。无需联网，推荐使用 Edge 或 Chrome。若使用压缩包，请完整解压后再打开名册。参考链接需要联网。','']
    write(root/'README.md','\ufeff'+'\n'.join(text))

def files():
    for h in HEROES:yield Path('Heroes')/h/MAIN
    for h in RIGS:
        for filename in media_names(h):
            yield Path('Heroes')/base(h)/filename
    yield Path('Heroes/pillager/Pillager-Scatter.mp4')
    yield Path('Compare.html')
    yield Path('README.md')
    yield Path(MAIN)

def validate_files(root):
    rel=list(files())
    assert len(rel)==len(set(rel))==268
    for path in rel:
        assert (root/path).stat().st_size>1000,path
    names=set()
    for row in json.loads(read(OUT/'cards.json')):
        for a in row['actions']:
            pair=(row['id'],a['id'])
            if pair in names:raise ValueError(pair)
            names.add(pair)
    assert len(names)==1269
    assert all((root/ref.split('#')[0]).is_file() for ref in re.findall(r'\]\(([^)]+)\)',read(root/'README.md')))
    print('Checked',len(rel),'files,',len(names),'actions',flush=True)

def publish(zip_file=False):
    validate_files(STAGE)
    for name in files():
        src=STAGE/name
        target=PUBLIC/name
        if not target.resolve().is_relative_to(PUBLIC.resolve()):raise ValueError(target)
        if len(name.parts)==1 and target.is_file() and not (OUT/'previous'/name).exists():
            sync(target,OUT/'previous'/name)
        sync(src,target)
    validate_files(PUBLIC)
    if zip_file:
        path=PUBLIC/'MobArena-Motion-52.zip'
        tmp=OUT/'bundle.pending'
        with ZipFile(tmp,'w',compression=ZIP_STORED) as zipout:
            for name in files():zipout.write(STAGE/name,Path('MobArena-Motion')/name)
        with ZipFile(tmp) as z:
            entries=z.infolist()
            assert len(entries)==len(list(files()))
            for f in entries:
                relative=Path(f.filename).relative_to('MobArena-Motion')
                assert (STAGE/relative).stat().st_size==f.file_size
        tmp.replace(path)
        print(path,path.stat().st_size,flush=True)

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--manual',type=Path,default=MANUAL)
    parser.add_argument('--step',choices=['all','gallery','release'],default='all')
    parser.add_argument('--publish',action='store_true')
    parser.add_argument('--zip',action='store_true')
    a=parser.parse_args()
    if a.step=='all':
        from combined.comparison import build
        assemble_pages(STAGE)
        items=actors()
        build(STAGE,items)
        rows=gallery_data(items,a.manual)
    if a.step!='release':
        if a.step=='gallery':rows=json.loads(read(OUT/'cards.json'))
        gallery(STAGE,rows)
        document(STAGE,rows)
    validate_files(STAGE)
    if a.publish:publish(a.zip)
    elif a.zip:parser.error('Use --publish with --zip')

if __name__=='__main__':main()
