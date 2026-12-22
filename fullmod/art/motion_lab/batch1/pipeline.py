"""Incrementally build isolated first-batch review files. Run via py -3.11 -B."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import subprocess as sp
import sys
from roster import AUTHORS, HEROES, REPO, ROOT, OUT

BPY = REPO/'target/v15/bpy/Scripts/python.exe'
if not BPY.is_file():
    BPY = Path(sys.executable)
LOGS = OUT/'logs'
BUILD = ROOT/'build.py'
def newer(dst, srcs):
    return dst.is_file() and all(p.is_file() and dst.stat().st_mtime_ns >= p.stat().st_mtime_ns for p in srcs)

def run(hero):
    mod = AUTHORS[hero]
    paths = list(ROOT.glob(mod+'*.py')) + [BUILD]
    raw,blend,final = [OUT/k/(hero+s) for k,s in [('raw','.json'),('blend','.blend'),('final','.json')]]
    qa = OUT/'qa'/('bake_'+hero+'.json')
    folder = OUT/'review'/hero
    web = folder/'MobArena-Motion.html'
    stages = [
        ('author',sys.executable,[raw],paths),
        ('bake',BPY,[blend,final],[raw]),
        ('check',BPY,[qa],[blend,final]),
        ('web',sys.executable,[web,folder/blend.name],[final,blend,*ROOT.glob('viewer*')])]
    with (LOGS/(hero+'.log')).open('a',encoding='utf-8') as log:
        for name,exe,outputs,sources in stages:
            if all(newer(path,sources) for path in outputs): continue
            print(hero,name,flush=True)
            code = sp.run([exe,'-B',BUILD,name,hero],cwd=REPO,stdout=log,stderr=sp.STDOUT,creationflags=getattr(sp,'CREATE_NO_WINDOW',0)).returncode
            if code or not all(path.is_file() for path in outputs):
                print('ERROR',hero,name,code,flush=True)
                return 'error'
    return 'done' if newer(folder/'Review.mp4',[web,ROOT/'reel.py',ROOT/'reel_studio.js']) else 'reel'

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('heroes',nargs='*')
    parser.add_argument('--jobs',type=int,default=2)
    parser.add_argument('--render',action='store_true')
    args=parser.parse_args()
    ids=list(dict.fromkeys(args.heroes or HEROES))
    if not set(ids)<=set(HEROES): raise SystemExit('Out of batch')
    LOGS.mkdir(exist_ok=True,parents=True)
    with ThreadPoolExecutor(max_workers=args.jobs) as pool:
        result=dict(zip(ids,pool.map(run,ids)))
    todo=[h for h,r in result.items() if r=='reel']
    failed=[h for h,r in result.items() if r=='error']
    print('Need movies:',*todo,flush=True)
    if todo and args.render: sp.run([sys.executable,'-B',ROOT/'reel.py',*todo],cwd=REPO,check=True)
    if failed: raise SystemExit('Failed: '+' '.join(failed))
