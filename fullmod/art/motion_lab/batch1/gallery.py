"""Build a static studio index, with no network reads and no writes outside batch one."""
from pathlib import Path
import sys, re, json, argparse
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from batch1.roster import ROOT, HEROES, OUT
from batch1.viewer import portrait, _attack, _png, TEXTURES, DATA

# The external reference manual adds links only. Keep the roster usable offline.
MANUAL = OUT.parent / "MobArena-52英雄动画参考手册_LoL动作映射.md"
if not MANUAL.is_file():
    MANUAL = None
FIRST_NUMBERS = dict(zip(HEROES, (1, *range(3, 8), *range(9, 27), 38, 39, 40), strict=True))
REVIEW = OUT/'review'
HIGHLIGHTS = {
'skeleton':'q', 'stray':'q','bogged':'r','parched':'r','illusioner':'r',
'piglin':'w','vindicator':'r','piglin_brute':'q','wither_skeleton':'w',
'zombified_piglin':'e','zombie':'r','husk':'w','mutant_zombie':'r',
'iron_golem':'r','giant':'r','warden':'r','creaking':'q','enderman':'w','drowned':'q',
'evoker':'q','witch':'e','zombie_villager':'w','creeper':'e','charged_creeper':'r',
'vex':'e','blaze':'q','breeze':'w'}
def read(path):return json.loads(path.read_text('utf-8-sig'))
def references(manual, numbers=FIRST_NUMBERS):
    if manual is None:
        return {hero: (f"{index:02d}", []) for hero, index in numbers.items()}
    result={}
    for block in re.split(r'(?m)^#### ',manual.read_text('utf-8-sig'))[1:]:
        found=re.match(r'(\d+)\..+?（\x60(\w+)\x60）',block)
        if not found: continue
        num,id=found.groups()
        if id not in numbers: continue
        refs={}
        for label,url in re.findall(r'\[([^\]\n]{1,110})\]\((https://modelviewer\.lol/model-viewer\?id=\d+)\)',block.split('| 槽位')[0]):
            name=re.split(r'\s*[(（]',label.split('·')[-1].strip())[0].strip()
            if name:refs.setdefault(url,name)
        result[id]=(num,[[n,u] for u,n in refs.items()])
    if set(result)!=set(numbers):raise ValueError(set(numbers)-result.keys())
    return result

def card(h,refs,sample=False):
    d=read(OUT/'final'/f'{h}.json')
    qa=read(OUT/'qa'/f'bake_{h}.json')
    timeline=OUT/'qa'/f'view_{h}.json'
    chapters=read(timeline)['chapters'] if timeline.exists() or not sample else {}
    number,links=refs[h]
    weapon=DATA[h]['weapon']
    result=dict(id=h,name=d['name'],no=number,refs=links,hot=HIGHLIGHTS[h],portrait=portrait(h),
        count=qa['actions'],joints=qa['bones'],frames=qa['time_frames'],weapon=weapon['name'],
        kind='远程' if weapon['mode']=='ranged' else '近战',skills=[],passive=d['passive']['name'])
    for c in d['clips'][2:7]:
        code=c['id']
        icon=_attack(h) if code=='attack' else _png(TEXTURES/'item/skill'/h/(c['skillId']+'.png'))
        note=c.get('effect',{}).get('summary',d['basic'])
        result['skills'].append(dict(id=code,key='A' if code=='attack' else code.upper(),name=c['name'],
            icon=icon,desc=note,cue=c['cue'],sec=chapters.get(code,[0,1])))
    if not sample:
        assert set(chapters)=={c['id'] for c in d['clips']}
        assert all(s['icon'] for s in result['skills'])
        for f in ('MobArena-Motion.html',h+'.blend','Sheet.jpg','Cover.jpg','Review.mp4'):
            assert (REVIEW/h/f).stat().st_size>1000,(h,f)
    return result

def build(manual=MANUAL,sample=False):
    refs=references(manual)
    items=[card(h,refs,sample) for h in HEROES if not sample or (REVIEW/h/'Cover.jpg').exists()]
    print(len(items),'heroes,',sum(i['count'] for i in items),'clips,',sum(i['frames'] for i in items),'frames')
    html=(ROOT/'gallery.html').read_text('utf-8-sig')
    output=html.replace('%%HEROES%%',json.dumps(items,ensure_ascii=False,separators=(',',':')).replace('</','<\\/'))
    (REVIEW/'MobArena-Motion.html').write_text(output,'utf8')
    return items
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--manual',type=Path,default=MANUAL)
    parser.add_argument('--sample',action='store_true')
    args=parser.parse_args()
    build(args.manual,args.sample)
