"""Build the merged reviewers' chapter tables and new covers, without rewriting the sources.

py -3.11 -B fullmod/art/motion_lab/combined/media.py
Pass rig IDs for a partial rebuild; --covers-only does not touch QA tables.
"""
from __future__ import annotations

import argparse
import base64
from concurrent.futures import ThreadPoolExecutor
from io import BytesIO
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

from PIL import Image, ImageChops

LAB = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(LAB))
from batch2.batch2_reel import BY_ID, OUTPUT_ROOT, RIG_IDS, SKIP_REGEX, _plan_shots
from pillager_reel import plan as pillager_plan
from skeleton_reel import FPS, SETUP, SIZE, imageio_ffmpeg, sync_playwright

ROOT = LAB.parents[2] / 'target/motionlab/combined'
RIGS = (*RIG_IDS, 'pillager')
SLOTS = ('idle', 'move', 'attack', 'q', 'w', 'e', 'r')
# Pose, fraction (None for authored contact), camera azimuth and elevation.
# Wide or segmented rigs benefit from a raised camera with room for the tail;
# the two dragon forms use different weight-bearing phases and wing spreads.
PORTRAIT = {
    'spider_jockey': ('attack', None, -33, 17),
    'skeleton_horse_rider': ('attack', .31, -40, 12),
    'camel_husk': ('move', .24, 34, 12),
    'hoglin': ('attack', .34, -32, 19),
    'zoglin': ('move', .46, 38, 18),
    'killer_rabbit': ('idle', .22, -27, 13),
    'panda': ('attack', .29, 29, 14),
    'ravager': ('move', .17, -31, 15),
    'zombie_horse': ('attack', .3, 39, 12),
    'ender_dragon': ('move', .17, -38, 25),
    'ender_dragon_grounded': ('idle', .20, 40, 19),
    'bee': ('idle', .27, -31, 17),
    'phantom': ('move', .34, 29, 28),
    'ghast': ('attack', .29, -24, 10),
    'guardian': ('idle', .22, -37, 16),
    'elder_guardian': ('idle', .36, 35, 18),
    'wither': ('idle', .29, -18, 10),
    'zombie_nautilus': ('move', .21, 37, 11),
    'slime': ('attack', .31, -30, 14),
    'magma_cube': ('move', .28, 30, 15),
    'shulker': ('attack', .36, -29, 16),
    'spider': ('attack', .32, -30, 24),
    'cave_spider': ('move', .23, 29, 24),
    'endermite': ('move', .26, -43, 27),
    'silverfish': ('idle', .17, 45, 26),
    'pillager': ('attack', None, -42, 12),
}

# Rendering on the original stage avoids baking any captions or UI into
# Cover.jpg. Fit visible mesh vertices for this pose, not a long camera sweep.
COVER_JS = r"""
([id, fraction, yaw, el])=>{
  const clip=data.clips.find(c=>c.id===id);
  const at=fraction===null?clip.contact:Math.round(fraction*(clip.frames-1));
  if(at<0||at>=clip.frames)throw Error('No cover frame for '+key+'/'+id);
  const shot={id,frames:clip.frames,yaw,el,pan:0,hold:0,rate:1,reps:1};
  reel.plan([shot]);
  cam.clearViewOffset();cam.zoom=1;cam.updateProjectionMatrix();
  const canvas=reel.paint(0,at,true);
  const bounds=new T.Box3(),point=new T.Vector3(),scale=new T.Vector3();
  player.traverse(o=>{
    if(!o.isMesh||!o.visible||o.parent.name.startsWith('fx_'))return;
    o.getWorldScale(scale);
    if(Math.max(scale.x,scale.y,scale.z)<sy*.01)return;
    const attr=o.geometry.getAttribute('position');
    for(let i=0;i<attr.count;i++){
      point.fromBufferAttribute(attr,i).applyMatrix4(o.matrixWorld).project(cam);
      bounds.expandByPoint(point)
    }
  });
  const size=bounds.getSize(new T.Vector3()),center=bounds.getCenter(new T.Vector3());
  const zoom=Math.min(1.63/size.y,1.62/size.x);
  if(!Number.isFinite(zoom)||zoom<=0)throw Error('Invalid projection on '+key);
  const w=canvas.width,h=canvas.height;
  cam.zoom=zoom;
  cam.setViewOffset(w,h,w*center.x*zoom/2,-h*(center.y*zoom+.018)/2,w,h);
  return reel.paint(0,at,true).toDataURL('image/jpeg',.963).split(',')[1]
}
"""

# Make expected masks in the same font/alignment as skeleton_reel.SETUP.
# The decoded frame crop is x=40..679, y=788..845.
TITLES_JS = r"""
titles=>{
  const c=document.createElement('canvas');c.width=640;c.height=58*titles.length;
  const g=c.getContext('2d',{alpha:false});
  g.fillStyle='white';g.font='700 41px "Microsoft YaHei",sans-serif';
  titles.forEach((s,i)=>g.fillText(s,11,44+i*58));
  return c.toDataURL('image/png').split(',')[1]
}
"""


def paths(hero):
    directory = OUTPUT_ROOT.parent/'Pillager' if hero == 'pillager' else OUTPUT_ROOT/BY_ID[hero].folder
    stem = 'EnderDragonGrounded' if hero == 'ender_dragon_grounded' else directory.name
    return directory/'MobArena-Motion.html', directory/f'{stem}-Reel.mp4'


def timeline(hero, clips):
    shots = pillager_plan(clips, None) if hero == 'pillager' else _plan_shots(hero, clips, None)
    chapters = {}
    count = 0
    for shot in shots:
        name = shot['id']
        shot['start'] = count
        count += shot['frames']
        if name in chapters:
            # Pillager's two adjacent attack shots are the normal view and its
            # side-view slow motion. Preserve both under the same attack key.
            if chapters[name][1] != shot['start']/FPS:
                raise ValueError(f'{hero}: disjoint repeated chapter {name}')
            chapters[name][1] = count/FPS
        else:
            chapters[name] = [shot['start']/FPS, count/FPS]
    expected = {c['id'] for c in clips}
    if len(expected) != len(clips) or set(chapters) != expected or set(SLOTS)-expected:
        raise ValueError(f'{hero}: inconsistent chapter coverage: {set(chapters)^expected}, {set(SLOTS)-expected}')
    return shots, dict(chapters=chapters, frames=count)


def decode(hero, path, shots, table, masks):
    """Decode every frame, validate presentation times, then check both sides of every cut."""
    endpoints = [s['start']+j for s in shots for j in (0, s['frames']-1)]
    select = '+'.join(f'eq(n,{n})' for n in endpoints)
    vf = f"showinfo=checksum=0,select='{select}',crop=640:58:40:788,format=gray"
    cmd = [imageio_ffmpeg.get_ffmpeg_exe(), '-nostdin', '-hide_banner', '-nostats', '-xerror',
           '-threads', '4', '-filter_threads', '1', '-i', str(path), '-map', '0:v:0', '-vf', vf,
           '-fps_mode', 'passthrough', '-f', 'rawvideo', '-pix_fmt', 'gray', 'pipe:1']
    proc = subprocess.run(cmd, capture_output=True)
    log = proc.stderr.decode('utf8', errors='replace')
    if proc.returncode:
        raise RuntimeError(f'{hero}: decoding failed: {log[-1200:]}')
    match = re.search(r'config in time_base: (\d+)/(\d+), frame_rate: (\d+)/(\d+)', log)
    if not match:
        raise RuntimeError(f'{hero}: no frame rate')
    num,den,rate,unit = map(int, match.groups())
    if rate != FPS*unit:
        raise ValueError(f'{hero}: expected {FPS} fps, decoded {rate}/{unit}')
    frames = re.findall(r'\bn:\s*(\d+) pts:\s*(-?\d+) pts_time:\S+\s+duration:\s*(\d+).*? s:(\d+)x(\d+)', log)
    if len(frames) != table['frames']:
        raise ValueError(f"{hero}: decoded {len(frames)}, planned {table['frames']} frames")
    for j, frame in enumerate(frames):
        n, pts, duration, width, height = map(int, frame)
        if n != j or pts*num*FPS != j*den or duration*num*FPS != den or (width,height) != SIZE:
            raise ValueError(f'{hero}: unexpected frame timing or dimensions at {j}: {frame}')
    crops = Image.frombytes('L', (640, len(endpoints)*58), proc.stdout)
    checks = []
    for i, shot in enumerate(shots):
        expected = masks.crop((0,58*i,640,58*(i+1))).point(lambda x: 255 if x>145 else 0)
        scores = []
        for f in (2*i,2*i+1):
            actual = crops.crop((0,58*f,640,58*(f+1))).point(lambda x: 255 if x>155 else 0)
            intersection = ImageChops.darker(expected, actual).histogram()[255]
            area = expected.histogram()[255]+actual.histogram()[255]
            score = 2*intersection/max(1,area)
            if score < .87:
                raise ValueError(f"{hero}: title mismatch on frame {endpoints[f]} ({shot['name']}, {score:.3f})")
            scores.append(round(score,4))
        checks.append(dict(id=shot['id'], title=shot['name'], start=shot['start'],
                           end=shot['start']+shot['frames'], titleScores=scores))
    info = dict(hero=hero, frames=len(frames), seconds=len(frames)/FPS, fps=FPS, shots=checks)
    target = ROOT/'qa'/f'view_{hero}.json'
    target.write_text(json.dumps(table,ensure_ascii=False,indent=2)+'\n','utf8')
    print(f"[verified] {hero}: {len(frames)} frames, {len(shots)} shots, {len(table['chapters'])} actions",flush=True)
    return info


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('heroes',nargs='*')
    parser.add_argument('--covers-only',action='store_true')
    args = parser.parse_args()
    heroes = list(dict.fromkeys(args.heroes or RIGS))
    if set(heroes)-set(RIGS):
        parser.error(f'Unknown heroes: {set(heroes)-set(RIGS)}')
    for folder in ('qa','covers'):
        (ROOT/folder).mkdir(parents=True,exist_ok=True)
    edge = shutil.which('msedge') or str(Path(os.environ.get('ProgramFiles(x86)','C:/Program Files (x86)'))
                                          /'Microsoft/Edge/Application/msedge.exe')
    jobs = []
    with ThreadPoolExecutor(max_workers=4) as pool, sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=edge, headless=True, args=[
            '--no-first-run','--force_high_performance_gpu','--use-angle=d3d11',
            '--enable-webgl','--disable-background-timer-throttling'])
        page = browser.new_page(viewport=dict(width=1280,height=720))
        page.route('http://**/*',lambda r:r.abort())
        page.route('https://**/*',lambda r:r.abort())
        for hero in heroes:
            html, movie = paths(hero)
            page.goto(html.resolve().as_uri())
            page.wait_for_function("typeof clip!=='undefined' && !!clip && !document.querySelector('#loading').offsetWidth")
            if hero == 'ender_dragon_grounded':
                page.evaluate("()=>load('ender_dragon_grounded',0)")
            state = page.evaluate(SETUP, [1280,720,dict(hero=hero, skip=SKIP_REGEX)])
            shots, table = timeline(hero, state['clips'])
            if not args.covers_only:
                titles = page.evaluate(TITLES_JS, [s['name'] for s in shots])
                masks = Image.open(BytesIO(base64.b64decode(titles))).convert('L')
                jobs.append(pool.submit(decode,hero,movie,shots,table,masks))
            jpeg = base64.b64decode(page.evaluate(COVER_JS, PORTRAIT[hero]))
            with Image.open(BytesIO(jpeg)) as im:
                if im.size != (1280,720):
                    raise ValueError(f'{hero}: {im.size}')
                im.verify()
            (ROOT/'covers'/f'{hero}.jpg').write_bytes(jpeg)
            print(f"[cover] {hero} · {state['gpu']}",flush=True)
        browser.close()
    if jobs:
        audits = [job.result() for job in jobs]
        if set(heroes) == set(RIGS):
            (ROOT/'media-audit.json').write_text(json.dumps(audits,ensure_ascii=False,indent=2)+'\n','utf8')
        print(f"{len(audits)} reels, {sum(a['frames'] for a in audits)} frames, "
              f"{sum(len({s['id'] for s in a['shots']}) for a in audits)} unique rig actions")


if __name__=='__main__':
    main()
