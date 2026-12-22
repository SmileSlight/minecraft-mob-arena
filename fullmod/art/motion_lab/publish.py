"""Pack the Blender readback into an offline WebGL viewer. No web requests at playback."""
from compose import OUT,DIR,ASSETS,BATCHES,heroes,DATA,groups
from PIL import Image
import sys,json,base64,io,gzip,zipfile
from pathlib import Path
PUBLIC=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else OUT/'review'
PUBLIC.mkdir(parents=True,exist_ok=True)
def b64(b):return base64.b64encode(b).decode()
def compact(a):return json.dumps(a,ensure_ascii=False,separators=(',',':'))
def icon(file,n=90):
    if not file.exists():return ''
    im=Image.open(file).convert('RGBA');im.thumbnail((n,n),Image.Resampling.LANCZOS)
    dst=io.BytesIO();im.save(dst,format='WEBP',quality=90)
    return 'data:image/webp;base64,'+b64(dst.getvalue())
# Same-slot actions that do not have their own preview clip. Dragon forms
# instead have separate projects, so they resolve through the actual clip ID.
VARIANTS = {
    ('wither','chorus_skull'): '三首合唱期间',
    ('enderman','frenzy_step'): '展开夜庭后 4 秒内',
    ('enderman','hurl'): '抱起影砖后 4 秒内',
    ('enderman','return_image'): '隐遁后 3 秒内',
    ('piglin','bargain_bolt'): '易物后 4 秒内，三选一',
    ('piglin','bargain_ward'): '易物后 4 秒内，三选一',
    ('piglin','bargain_pearl'): '易物后 4 秒内，三选一',
}

def guide(hero, payload):
    source = hero.removesuffix('_grounded')
    spec = DATA[source]
    skills = spec['skills']
    active_ids = set()
    def entry(key):
        info = skills[key]
        text = {field:info[field].strip() for field in ('name', 'summary', 'description')}
        if not all(text.values()):
            raise ValueError(f'Missing skill text: {source}/{key}')
        if info['slot'] > 0:
            active_ids.add((source,key))
        return dict(id=key, **text)

    passive = payload['passive'] = entry(spec['passiveId'])
    weapon = spec['weapon']
    mode = '远程' if weapon['mode']=='ranged' else '近战'
    base_range = spec['stats']['attack_range']
    payload['basic'] = f"{weapon['name']} · {mode} · 基础射程 {base_range:g} 格"
    if source == 'ender_dragon':
        ground = hero.endswith('_grounded')
        payload['basic'] = '栖落撕咬 · 近战 · 3.1 格' if ground else '溅射龙火弹 · 远程 · 7.4 格'
        passive['summary'] = ('撕咬附加魔法伤害并回复生命，切换形态会凝聚末影水晶。' if ground else
                              '火弹会溅射附近敌人，切换形态会凝聚末影水晶。')
    for slot,clip in enumerate(payload['clips'][3:],1):
        key = clip['skillId']
        if skills[key]['slot']!=slot or skills[key]['name']!=clip['name']:
            raise ValueError(f'Outdated clip: {hero}/{key}')
        skill = clip['effect'] = entry(key)
        if source=='ender_dragon' and key=='glide':
            skill['name'] = '振翼升天' if ground else '天陨扑杀'
            dive, flight, shared = skill['description'].rstrip('。').split('。')
            skill['description'] = (flight if ground else dive)+'。'+shared+'。'
            skill['summary'] = ('震退近敌，向准星方向腾飞，解除减速并进入翱翔形态。' if ground else
                                '向准星俯冲，落地击飞带裂晶的敌人，获得护盾并进入栖落形态。')
        elif source=='ender_dragon' and key=='perch_cataclysm':
            skill['summary'] = '免控咆哮，击飞周围敌人并获得减伤。左右各升起一座水晶，脚下形成酸池。'
        skill['variants'] = [dict(entry(k),when=when) for (owner,k),when in VARIANTS.items()
                             if owner==source and k!=key and skills[k]['slot']==slot]
    return active_ids

def make():
    table={};content={}; stats=[];covered=set()
    for h in heroes:
        source=h.replace('_grounded','')
        main=DATA[source]
        data=json.loads((OUT/'final'/f'{h}.json').read_text('utf8'))
        covered.update(guide(h,data))
        batch=next(i for i,a in enumerate(BATCHES) if source in a)
        portrait=icon(ASSETS/'textures/gui/costume_portrait'/f'{source}.png',110) or icon(ASSETS/'textures/item/portrait'/f'{source}.png',110)
        table[h]=dict(name=main['name'], portrait=portrait, batch=batch,style=groups[h])
        for cl in data['clips']:
            cl['icon']=icon(ASSETS/'textures/item/skill'/source/(cl['skillId']+'.png'))
            if cl['id']=='attack':cl['icon']=icon(ASSETS/'textures/item/basic'/(source+'.png')) or icon(ASSETS/'textures/item/weapon'/source/'attack.png')
            for key,v in cl['tracks'].items():
                if v.count(v[0])==len(v):cl['tracks'][key]=v[:1]
        data['hover']=groups[h] in ['spirits','aquatic','flight'] and h not in ['shulker','ender_dragon_grounded']
        stats.append([h,main['name'],len(data['bones']),sum(len(x['boxes']) for x in data['bones'].values()),len(data['clips']),sum(c['frames'] for c in data['clips'])])
        content[h]=b64(gzip.compress(compact(data).encode(),compresslevel=5,mtime=0))
    expected={(owner,k) for owner,d in DATA.items() for k,v in d['skills'].items() if (v.get('slot') or 0)>0}
    if expected != covered:
        raise ValueError(f'Unmapped skill descriptions: {sorted(expected ^ covered)}')
    print('Passives and active skills:',len(DATA),len(covered))
    print('hero, bones, boxes, actions, frames',len(stats),*map(sum,zip(*(r[2:] for r in stats))))
    (OUT/'summary.json').write_text(compact(stats),'utf8')
    (OUT/'assets.js').write_text('const CATALOG='+compact(table)+', LIST='+compact(BATCHES)+', BUNDLES='+compact(content)+';','utf8')
def viewer(studio_link=''):
    lib=(OUT/'three.min.js').read_text('utf8')
    lic=(OUT/'three.LICENSE').read_text('utf8')
    page=(DIR/'review.html').read_text('utf8').replace('<!--STUDIO_LINK-->',studio_link)
    page=page.replace('/*LIB*/','/*'+lic+'*/\n'+lib).replace('/*DATA*/',(OUT/'assets.js').read_text('utf8'))
    editor='\n'.join((DIR/name).read_text('utf8') for name in (
        'bone_labels.js', 'pose_ik.js', 'pose_editor.js'))
    page=page.replace('/*EDITOR_CSS*/',(DIR/'pose_editor.css').read_text('utf8'))
    page=page.replace('/*POSE_EDITOR*/',editor)
    (PUBLIC/'MobArena-Motion.html').write_text(page,encoding='utf8')
def with_studios(*pages):
    """Publish only the linked pages. Standalone exports stay self-contained."""
    links=[]
    for hero,source in pages:
        directory=PUBLIC/hero.capitalize()
        directory.mkdir(exist_ok=True)
        anchor='roster' if hero=='skeleton' else f'roster/{hero}'
        back=(f'<a id="switchStudio" class="studioLink" href="../MobArena-Motion.html#{anchor}">'
              '<svg viewBox="0 0 20 20" aria-hidden="true">'
              '<path d="M2 2h6v6H2z M12 2h6v6h-6z M2 12h6v6H2z M12 12h6v6h-6z"/></svg>'
              f'切换英雄<span>{sum(map(len,BATCHES))} 位</span></a>')
        source.publish(directory,back)
        name=DATA[hero]['name']
        link_id='switchStudio' if hero=='skeleton' else hero+'Studio'
        links.append(f'<a id="{link_id}" class="studioLink" href="{directory.name}/MobArena-Motion.html">'
                     f'<img data-hero="{hero}" alt="">{name}专版<span>{len(source.STATES)} 段动作</span></a>')
    viewer('<div class="studioLinks">'+''.join(links)+'</div>')

def paired():
    import skeleton_studio
    with_studios(('skeleton',skeleton_studio))

def studios():
    import skeleton_studio,pillager_studio
    with_studios(('skeleton',skeleton_studio),('pillager',pillager_studio))

def pack():
    for n,b in enumerate(BATCHES,1):
        with zipfile.ZipFile(PUBLIC/f'MobArena-Blender-0{n}.zip','w') as z:
            for index,key in enumerate(b,1):
                z.write(OUT/'blend'/(key+'.blend'),f'{index:02d}_{key}.blend')
                if key=='ender_dragon':
                    z.write(OUT/'blend/ender_dragon_grounded.blend',f'{index:02d}_ender_dragon_grounded.blend')
            z.write(DIR/'README.md','README.md')
            z.writestr('英雄名册.txt', '\n'.join(f'{i:02d}   {DATA[key]["name"]}   {key}'+(f'\n{i:02d}   末影龙 · 栖落   ender_dragon_grounded' if key=='ender_dragon' else '') for i,key in enumerate(b,1)).encode('utf-8-sig'))
if __name__=='__main__':
    what=sys.argv[2:] or ['make','viewer','pack']
    for op in what:globals()[op]()
