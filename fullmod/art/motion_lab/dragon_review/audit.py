from pathlib import Path
import json
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from dragon_review.source import RIGS, atlas, bind
from verify_skeleton_clearance import world
import numpy as np

def check(root):
    report={}
    for rig in RIGS:
        data=json.loads((root/'final'/(rig+'.json')).read_text('utf8'))
        bones=data['bones']
        assert data['triangleAtlas']==atlas(rig)
        assert {k:v for k,v in bones.items() if not k.startswith('fx_')}==bind(rig)
        stats=report[rig]={}
        print(rig,flush=True)
        for clip in data['clips']:
            sample={}
            for name,(_,_,hi) in world(bones,clip,rate=2):
                if name.startswith('fx_'):continue
                yy=hi[:,0,1]-24.
                sample[name]=(round(float(yy.max()),4),int(yy.argmax())*.5)
            stats[clip['id']]=sample
            leaks={k:v for k,v in sample.items() if v[0]>.01}
            if leaks:print(clip['id'],leaks,flush=True)
    (root/'qa').mkdir(exist_ok=True)
    (root/'qa'/'floor.json').write_text(json.dumps(report,indent=1),'utf8')

if __name__=='__main__':
    check(Path(__file__).resolve().parents[4]/'target/motionlab/dragon_review')
