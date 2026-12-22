"""Author independent poses from the supplied geometry. Run from the repository root."""
from pathlib import Path
from importlib import import_module
import math, sys, json, os
from geometry import build, ASSETS
DIR=Path(__file__).resolve().parent
OUT=DIR.parents[2]/'target/motionlab'
TEAMS={
'archery':'skeleton stray bogged parched pillager illusioner',
'melee':'drowned wither_skeleton zombified_piglin piglin piglin_brute vindicator',
'casters':'zombie husk evoker witch enderman zombie_villager',
'heavy':'warden iron_golem mutant_zombie giant creaking',
'wild':'panda ravager hoglin zoglin killer_rabbit',
'riders':'camel_husk zombie_horse skeleton_horse_rider spider_jockey',
'elastic':'creeper charged_creeper slime magma_cube',
'flight':'bee phantom ender_dragon vex',
'swarm':'spider cave_spider silverfish endermite',
'spirits':'wither blaze breeze ghast',
'aquatic':'guardian elder_guardian shulker zombie_nautilus'}
groups={id:k for k,n in TEAMS.items() for id in n.split()}
groups['ender_dragon_grounded']='flight'
heroes=list(groups)
BATCHES=[heroes[:18],[h for h in heroes[18:36] if h!='spider_jockey'],
         heroes[36:42]+['spider_jockey']+heroes[42:52]]
DATA=json.loads((ASSETS.parents[1]/'data/mobarena/mobarena/catalog/default.json').read_text('utf8'))['professions']
assert [len(b) for b in BATCHES]==[18,17,17] and set(sum(BATCHES,[]))==set(DATA)
MOVES=['idle','move','attack','q','w','e','r']
def quat(x,y,z):
    a,b,c=[math.radians(i)*.5 for i in (x,y,z)]
    i,j,k=map(math.sin,(a,b,c));l,m,n=map(math.cos,(a,b,c))
    return [i*m*n-l*j*k,l*j*n+i*m*k,l*m*k-i*j*n,l*m*n+i*j*k]
def mot(hero):
    mod=import_module('motions.'+groups[hero])
    base=hero.replace('_grounded','')
    h=DATA[base]
    b=build(hero)['bones']
    f=ASSETS/'action_profiles'/(base+'.json')
    timings=json.loads(f.read_text('utf8')) if f.exists() else {}
    clips=[]
    for index,action in enumerate(MOVES):
        slot=index-2
        opts=[k for k,v in h['skills'].items() if v.get('slot')==slot] if slot>0 else []
        sk=opts[-int(base!=hero)] if opts else action
        name=h['skills'][sk]['name'] if opts else ['待机','移动','普攻','一技能','二技能','三技能','终极技能'][index]
        meta=timings.get(sk,{})
        wind=meta.get('contactMs',0); dur=meta.get('durationMs',0)
        target=getattr(mod,'duration',lambda *args:None)(hero,action)
        duration=target or {('magma_cube','w'):1.85,('creeper','r'):1.65,('charged_creeper','r'):1.64}.get((hero,action)) or max([2.6,.86,.94,1.08,1.2,1.15,1.55][index],min(dur/1000,2.5))
        fps=40
        count=round(duration*fps)
        contact=round(.42*count) if slot>=0 else -1
        poses=[]
        for i in range(count+1):
            t=i/count if contact<0 else .42*i/contact if i<=contact else .42+.58*(i-contact)/(count-contact)
            poses.append(mod.sample(hero,action,t,b))
        tracks={}
        orphan=set().union(*poses)-set(b)
        if orphan: print('unused',hero,action,list(orphan)[:5])
        for key in b:
            if not any(key in p for p in poses): continue
            series=[]
            for pose in poses:
                v=list(pose.get(key,[0,0,0]))
                if len(v) not in (3,6,9):raise ValueError((hero,key,v))
                v+=[0,0,0,0,0,0,1,1,1][len(v):]
                q=quat(*v[:3])
                if series and sum(u*w for u,w in zip(q,series[-1][3:7]))<0:q=[-x for x in q]
                p=[round(float(x),6) for x in [*v[3:6],*q,*v[6:9]]]
                assert all(math.isfinite(x) for x in p), (hero,key,p)
                series.append(p)
            tracks[key]=series
        clips.append(dict(id=action,name=name,skillId=sk,fps=fps,frames=count+1,contact=contact,logicContact=wind,logicDuration=dur,tracks=tracks))
    payload=dict(id=hero,name=h['name']+(' · 栖落' if base!=hero else ''),bones=b,clips=clips)
    (OUT/'raw').mkdir(parents=True,exist_ok=True)
    (OUT/'raw'/(hero+'.json')).write_text(json.dumps(payload,ensure_ascii=False,separators=(',',':')),'utf8')
    print('POSE',hero,len(b),sum(len(x['boxes']) for x in b.values()),sum(len(x['tracks']) for x in clips),flush=True)
if __name__=='__main__':
    import traceback
    failed=[]
    for key in sys.argv[1:] or heroes:
        try:mot(key)
        except Exception:traceback.print_exc();failed.append(key)
    if failed:raise SystemExit(str(failed))
