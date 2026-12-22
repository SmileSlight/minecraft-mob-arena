"""Single-file, local-only seven-slot comparison studio with optional full actions.

Reuse the reviewer's IK and lock semantics. The initial seven actions and the
extra clips are compressed separately; selecting a different hero does not pay
for the rest of its animation library.
"""
import base64
import gzip
import json
from pathlib import Path

from batch1.roster import HEROES as FIRST
from batch1.viewer import _patch, portrait
from batch2.registry import HEROES as SECOND
from compose import MOVES, groups

HERE = Path(__file__).resolve().parent
LAB = HERE.parent
SHARED = LAB.parents[2] / "target/motionlab"
GROUND = 'ender_dragon_grounded'


def _read(path):
    return path.read_text(encoding="utf8")


def _compact(data):
    return json.dumps(data, ensure_ascii=False, allow_nan=False, separators=(',', ':'))


def _safe(data):
    return _compact(data).replace('</', '<\\/')


def _encode(data):
    return base64.b64encode(gzip.compress(_compact(data).encode(), compresslevel=4, mtime=0)).decode('ascii')


def _span(s, start, end, text):
    i = s.index(start)
    j = s.index(end, i)
    return s[:i] + text + s[j:]


def _editor():
    # Replace retired bow labels at the source and preserve each rig family's
    # more specific names (e.g. both batches have an fx_chain).
    labels = _span(_read(LAB/'bone_labels.js'), '  const weapons = {', '  const sign =',
                   "  const weapons = Object.fromEntries(Object.entries(CATALOG).map(([id,row])=>[id,row.weapon]));\n")
    first = _patch(_read(LAB/'batch1/viewer_labels.js'), 'CATALOG[studioHero].weapon', 'CATALOG[hero].weapon')
    second = _read(LAB/'batch2/batch2_bone_labels.js')
    second = _patch(second, 'extra[name]||origLabel(name,hero)',
                    '(CATALOG[hero]?.series===2&&extra[name])||origLabel(name,hero)')
    editor = _read(LAB/'pose_editor.js')
    for old, new in (
        ("label=b=>boneLabel(b,key)", "label=b=>CATALOG[key].series===1?batchLabel(b,key):boneLabel(b,key)"),
        ("storage=solo?'motion-pose-'+studioEdition:'motion-pose-v1'", "storage='motion-pose-'+studioEdition"),
        ("...(solo?{studio:studioEdition}:{})", "studio:studioEdition"),
        ("assert(solo?obj.studio===studioEdition:!obj.studio)", "assert(obj.studio===studioEdition)"),
        ("studioHero==='pillager'", "key==='pillager'"),
        ("||solo&&projectile.test(n)", "||projectile.test(n)"),
        ("(solo?clip.name:clip.effect?.name||clip.name)", "clip.name"),
        ("(await readHero(row.hero))", "(await readHero(row.hero,!standard.includes(row.action)))"),
        ("const src=await readHero(hero),", "const src=await readHero(hero,!standard.includes(act)),"),
        ("if(key==='pillager'){", """if(key==='bogged')preset('双臂＋吹管',['left_arm','left_forearm','left_hand','right_arm','right_forearm','right_hand','weapon']);
     if(key==='pillager'){"""),
    ):
        editor = _patch(editor, old, new)
    return '\n'.join((labels, first, second, _read(LAB/'pose_ik.js'), editor))


def _page():
    page = _read(LAB/'review.html')
    page = _span(page, 'const projectile=', 'function render()', _read(HERE/'comparison_camera.js'))
    page = _span(page, 'function select(i,reset=false)', "$('nameBlock').onclick=", _read(HERE/'comparison.js'))
    page = _span(page, '/*SKELETON_JS*/', 'requestAnimationFrame(tick);\n</script>',
                 "window.addEventListener('hashchange',openRoute);openRoute();\n")
    page = _span(page, "   if(next>=1&&cycling", '   t=next%1',
                 "   if(next>=1&&cycling&&++cycles>=Math.ceil(2/duration))cycleNext();\n")
    page = _span(page, " $('hudtxt').textContent=clip.contact<0?", '\n}', ' phaseLabel(f);')
    page = _span(page, 'const studioEdition=', 'let batch=0,', """const studioEdition='all-heroes-v1';
const studioName='全英雄对照',noteStore='motion-review-'+studioEdition;
""")
    links = """<div id="compareNav">
<a class="studioLink" id="switchStudio" href="./MobArena-Motion.html"><svg viewBox="0 0 20 20" aria-hidden="true"><path d="M2 2h6v6H2zM12 2h6v6h-6zM2 12h6v6H2zM12 12h6v6h-6z"/></svg>返回名册</a>
<a class="studioLink" id="openStudio" href="./Heroes/skeleton/MobArena-Motion.html" title="进入当前英雄专版">进入专版</a>
</div>
<div id="lookup"><input type="search" id="searchHero" aria-label="查找英雄或武器" placeholder="搜索英雄或武器" autocomplete="off"><button id="clearHero" aria-label="清除搜索" hidden>×</button></div>
<div id="emptyList" hidden>未找到匹配的英雄</div>"""
    for old,new in (
        ('英雄动作审阅室</title>', '全英雄动作对照</title>'),
        ('英雄动作审阅室</div>', '全英雄动作对照</div>'),
        ('<!--STUDIO_LINK-->', links),
        ('<div id="role"></div>', '<div id="role"></div><label id="motionMenu"><span></span><select id="motionSelect" aria-label="查看全部动作"></select></label>'),
        ("$('nameBlock').onclick=e=>{if(matchMedia('(max-width:710px)').matches&&e.target.tagName!=='BUTTON')",
         "$('nameBlock').onclick=e=>{if(matchMedia('(max-width:710px)').matches&&!e.target.closest('button,label,select'))"),
        ("if(studioHero==='pillager')player.traverse", "player.traverse"),
        ("if(o.isMesh&&!projectile.test(o.parent.name))", "if(o.isMesh&&!o.parent.userData.transient)"),
        (" else box.setFromObject(player,true);", " if(box.isEmpty())box.setFromObject(player,true);"),
        ("(nodes[b.parent]||player).add(o);nodes[name]=o;", """(nodes[b.parent]||player).add(o);
 o.userData.transient=projectile.test(name)||!!o.parent.userData.transient;nodes[name]=o;"""),
        ("if(studioHero==='pillager'&&projectile.test(bone.name))", "if(bone.userData.transient)"),
        ("let p=a.length>1?a[i]:a[0],r=a[i+1]||p;", """let p=a.length>1?a[i]:a[0],r=a[i+1]||p;
  // A hidden particle can be parked at the origin. Never interpolate the
  // transform from/to its parking place through the visible model.
  if(b.userData.transient&&p!==r){
    const off=x=>Math.max(x[7],x[8],x[9])<=.0011;
    if(off(p)!==off(r)){if(m<.5)r=p;else p=r}
  }"""),
        ("v.when+' · 无独立动作'", "v.when||''"),
        ("if(solo&&which>=7&&clip.cue)", "if(which>=7&&clip.cue)"),
        ("if(solo&&clip.cue)", "if(clip.cue)"),
        ("(solo?clip.name:clip.effect?.name||clip.name)", "clip.name"),
        ("例如：弓弦松开后，肩膀回得太快。", "例如，投出后肩膀回得太快。"),
        ("查找骨骼，如手、弓、手腕", "查找骨骼，如手掌、手腕、翅膀"),
        ("JSON.stringify(notes,null,2)", "JSON.stringify({format:'mobarena-pose-v1',version:1,studio:studioEdition,notes,motions:{}},null,2)"),
        ("/*EDITOR_CSS*/", _read(LAB/'pose_editor.css')),
        ("/*SKELETON_CSS*/", _read(HERE/'comparison.css')),
        ("/*POSE_EDITOR*/", _editor()),
        ("/*LIB*/", '/*'+_read(SHARED/'three.LICENSE')+'*/\n'+_read(SHARED/'three.min.js')),
    ):
        page = _patch(page, old, new)
    from dragon_review.web import enhance
    return enhance(page)


def build(root, actors):
    first = [*FIRST, 'pillager']
    numbering = {s.id:s.index for s in SECOND}
    numbering['pillager']=2
    free = [n for n in range(1,53) if n not in numbering.values()]
    numbering.update(zip(FIRST,free,strict=True))
    first.sort(key=numbering.get)
    second = [h.id for h in SECOND if h.id != GROUND]
    roster = [first,sorted(second,key=numbering.get)]
    if set(actors) != set(first+second+[GROUND]) or len(actors)!=53:
        raise ValueError('Comparison review requires 52 heroes plus the grounded dragon.')
    page = _page()
    catalog, primary = {}, {}
    before, after = page.split('/*DATA*/')
    root = Path(root)
    root.mkdir(parents=True,exist_ok=True)
    target = root/'Compare.html'
    tmp = target.with_suffix('.pending')
    # Inert script tags hold compressed extra clips. No file:// fetch and
    # no startup parse of the large secondary libraries.
    with tmp.open('w',encoding='utf8',newline='\n') as out:
        out.write(before)
        for key in first+second+[GROUND]:
            actor = actors[key]
            source = key.removesuffix('_grounded')
            clips = actor['clips']
            if [c['id'] for c in clips[:7]] != list(MOVES):
                raise ValueError(f'Incompatible motion slots for {key}')
            catalog[key] = dict(name=actor['name'],portrait=portrait(source),series=1 if source in first else 2,
                                number=numbering[source], style=groups[key], weapon=actor['basic'].split(' · ')[0],
                                actions=[[c['id'],c['name'],c.get('group','')] for c in clips])
            primary[key] = _encode(dict(actor, clips=clips[:7]))
        out.write('const CATALOG='+_safe(catalog)+',LIST='+_safe(roster)+',BUNDLES='+_safe(primary)+';')
        for key,actor in actors.items():
            out.write(f'</script><script type="application/octet-stream" id="extra-{key}">')
            out.write(_encode(actor['clips'][7:]))
        out.write(after)
    tmp.replace(target)
    return target
