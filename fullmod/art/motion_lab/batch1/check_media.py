"""Fully decode all review movies, compare with chapter timing, verify posters."""
import json
from pathlib import Path
import re, sys, subprocess
from concurrent.futures import ThreadPoolExecutor
from reel import OUT, HEROES, imageio_ffmpeg
from PIL import Image
EXE=imageio_ffmpeg.get_ffmpeg_exe()
def check(h):
    root=OUT/'review'/h
    qa=OUT/'qa'
    info=json.loads((qa/f'view_{h}.json').read_text('utf8'))
    for name in ('Sheet.jpg','Cover.jpg'):
        with Image.open(root/name) as img:
            assert min(img.size)>=720
            img.verify()
    result=subprocess.run([EXE,'-v','error','-xerror','-threads','2','-i',str(root/'Review.mp4'),
      '-map','0:v:0','-progress','pipe:1','-f','null','-'],capture_output=True,text=True,check=True)
    n=int(re.findall(r'(?m)^frame=(\d+)',result.stdout)[-1])
    assert n==info['frames'], (h,n,info['frames'])
    assert abs(max(e for s,e in info['chapters'].values())-n/30)<1e-4
    print(h,n,flush=True)
    return n

if __name__=='__main__':
    with ThreadPoolExecutor(max_workers=3) as pool:results=dict(zip(HEROES,pool.map(check,HEROES)))
    (OUT/'qa'/'movies.json').write_text(json.dumps(results,indent=2),'utf8')
    print('Total decoded',sum(results.values()))
