"""Export the full first-batch motion library from standalone, offline HTML.

From the repository root, run:
    py -3.11 -B fullmod/art/motion_lab/batch1/reel.py stray bogged
    py -3.11 -B fullmod/art/motion_lab/batch1/reel.py --all --stills-only

The source HTML and its notes remain untouched. A temporary headless Edge
profile renders the original WebGL scene; WebCodecs encodes deterministic
frame timestamps before FFmpeg remuxes the Annex B stream to MP4.
"""
from __future__ import annotations

import argparse
import base64
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from batch1.roster import HEROES, OUT
from skeleton_reel import SETUP, imageio_ffmpeg, sync_playwright

SIZE = (1280, 720)
FPS = 30
STUDIO = HERE.joinpath('reel_studio.js').read_text('utf8')
SKIP = r'^fx_|^bolt_|arrow|projectile|tracer|^smoke_ball$|^bone_blade$|boomerang|dart|shard|vial|^coin$|shadow_brick'
LINKED = [['death', 'revive', 'respawn', 'rise', 'rebirth'],
          ['deploy', 'aim', 'track', 'fire', 'finale', 'stow']]
HEAVY = {'iron_golem', 'warden', 'giant', 'mutant_zombie'}
MAGIC = {'witch', 'zombie_villager', 'evoker', 'blaze', 'breeze', 'vex', 'illusioner'}
ATTACK_VIEW = {'skeleton': (-49, 13, 0), 'stray': (35, 12, 0), 'bogged': (-33, 12, 0)}
# The elevated views show floor effects. Profiles retain forward depth for
# the head of an axe, the extended wrist and the long end of the crossbow.
CAMERAS = {
    'idle': (-28, 11, 16), 'ready': (-37, 14, 8), 'inspect': (24, 15, -11),
    'walk': (36, 11, -9), 'move': (-64, 12, 9), 'sprint': (52, 11, -9),
    'strafe': (-14, 16, 0), 'turn': (-26, 15, 0),
    'attack': (-42, 13, 0), 'crit': (-53, 14, 6), 'attack2': (36, 14, -7),
    'q': (-53, 18, 8), 'w': (32, 24, -10), 'e': (-61, 20, 6), 'r': (-34, 24, 9),
    'passive': (-28, 14, 8), 'hurt': (-32, 14, 0), 'stun': (-32, 14, 0),
    'taunt': (-31, 15, 13), 'recall': (28, 14, -19),
}
for group, angle in zip(LINKED, [(-36, 14, 0), (58, 16, 0)]):
    CAMERAS.update(dict.fromkeys(group, angle))
CAMERAS.update(dict.fromkeys(('draw_in', 'aim', 'release'), (-67, 20, 0)))


def camera(hero, action, index):
    if action.startswith('strafe'):
        return CAMERAS['strafe']
    if hero in ATTACK_VIEW and action == 'attack':
        return ATTACK_VIEW[hero]
    if hero in HEAVY and action == 'attack':
        return -39, 10, 0
    if hero in MAGIC and action == 'attack':
        return -32, 14, 0
    if hero in {'creeper', 'charged_creeper'} and action in ('q', 'r'):
        return -32, 27, 9
    if hero == 'pillager' and action == 'aim':
        return 58, 16, 0
    return CAMERAS.get(action, [(-35, 16, 8), (34, 15, -8), (-52, 18, 6)][index%3])


def schedule(hero, clips, studio):
    table = {c['id']: c for c in clips}
    if set(table) != set(studio['order']) or len(studio['order']) != len(clips):
        raise ValueError(f'{hero} has duplicate or missing action IDs')
    shots = []
    for i, action in enumerate(studio['order']):
        c = table[action]
        yaw, el, pan = camera(hero, action, i)
        last = c['frames'] - 1
        seconds = last / c['fps']
        if seconds <= 0:
            raise ValueError(f'{hero} / {action}: empty action')
        loop = action in studio['loops']
        reps = 2 if loop and seconds < 1.10 else 1
        rate = .65 if not loop and seconds < .80 else .8 if not loop and seconds < 1.12 else 1.
        frames = round(seconds*reps*FPS/rate) + 1
        mark = c['contact']
        if action == 'death':
            mark = round(.79*last)
        elif mark < 0:
            mark = round(last*(.22 if loop else .48))
        elif action in {'q','w','e','r'} and mark < .13*last:
            mark = min(last, mark+round(.17*c['fps']))
        # Fractional *video* timing samples the exact integer source pose,
        # including the first frame in which a thrown prop is visible.
        at = mark/last*(frames-1)/reps
        shots.append(dict(id=action, name=c['name'], yaw=yaw, el=el, pan=pan,
                          rate=rate, reps=reps, frames=frames, hold=0, at=at, source=mark))
    return shots


def encode(page, shots, out):
    """Try accelerated, frame-exact H.264. Software fallback for unsupported builds."""
    ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
    args = [ffmpeg, '-y', '-v', 'error', '-r', str(FPS)]
    tail = ['-an', '-movflags', '+faststart', str(out)]
    for mode in ('prefer-hardware', 'prefer-software'):
        try:
            with page.expect_download(timeout=180_000) as result:
                url = page.evaluate('mode=>batchReel.movie(mode)', mode)
            stream = result.value
            try:
                subprocess.run(args+['-f', 'h264', '-i', str(stream.path()), '-c:v', 'copy']+tail,
                               check=True)
            finally:
                page.evaluate('url=>URL.revokeObjectURL(url)', url)
                stream.delete()
            return mode
        except Exception as err:
            print(f'{mode} unavailable: {err}', flush=True)
    encoder = subprocess.Popen(args + ['-f','image2pipe','-vcodec','mjpeg','-i','-',
                                        '-c:v','libx264','-crf','16','-preset','veryfast',
                                        '-pix_fmt','yuv420p']+tail, stdin=subprocess.PIPE)
    try:
        for i, shot in enumerate(shots):
            for offset in range(0, shot['frames'], 8):
                js = list(range(offset, min(shot['frames'],offset+8)))
                for frame in page.evaluate('([i,js])=>batchReel.jpegs(i,js)', [i,js]):
                    encoder.stdin.write(base64.b64decode(frame))
    finally:
        encoder.stdin.close()
        if encoder.wait():
            raise RuntimeError('FFmpeg software encoding failed')
    return 'jpeg / x264'


def check_movie(path, frames):
    """Check the muxed track before replacing any existing usable file."""
    samples = imageio_ffmpeg.read_frames(str(path))
    try:
        info = next(samples)
        if (info['codec'] != 'h264' or info['size'] != SIZE or info['fps'] != FPS
                or abs(info['duration']*FPS - frames) >= 1):
            raise ValueError(f'{path}: expected {frames} frames at {FPS} fps, received {info}')
        if len(next(samples)) != SIZE[0]*SIZE[1]*3:
            raise ValueError(f'{path}: truncated first frame')
    finally:
        samples.close()


def render(page, root, hero, stills_only):
    started = time.monotonic()
    directory = root / hero
    source = directory / 'MobArena-Motion.html'
    if not source.is_file():
        raise FileNotFoundError(source)
    page.goto(source.resolve().as_uri())
    page.wait_for_function("typeof clip!=='undefined' && !!clip && !document.querySelector('#loading').offsetWidth")
    profile = dict(hero=hero, skip=SKIP, linked=LINKED)
    state = page.evaluate(SETUP, [*SIZE,profile])
    studio = page.evaluate(STUDIO, [*SIZE,FPS])
    shots = schedule(hero, state['clips'], studio)
    frames = sum(s['frames'] for s in shots)
    print(f"{hero} · {state['gpu']} · {len(shots)} actions · {frames} frames · {frames/FPS:.2f}s", flush=True)
    page.evaluate('s=>batchReel.plan(s)', shots)
    index = next(i for i,s in enumerate(shots) if s['id']=='attack')
    stills = page.evaluate('i=>batchReel.stills(i)',index)
    for key in ['sheet', 'cover']:
        path = directory / (key.title()+'.jpg')
        temp = path.with_suffix('.writing.jpg')
        temp.write_bytes(base64.b64decode(stills[key], validate=True))
        temp.replace(path)
    if not stills_only:
        movie = directory/'Review.mp4'
        temp = directory/'Review.writing.mp4'
        try:
            mode = encode(page, shots, temp)
            check_movie(temp, frames)
            temp.replace(movie)
        finally:
            temp.unlink(missing_ok=True)
    else:
        mode = 'stills'
    print(f'{hero} · {mode} · {time.monotonic()-started:.1f}s · {directory}',flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('heroes', nargs='*')
    parser.add_argument('--all',action='store_true',help='Export every first-batch hero')
    parser.add_argument('--root',type=Path,default=OUT/'review',help='Parent of the standalone hero folders')
    parser.add_argument('--stills-only',action='store_true',help='Export Cover.jpg and Sheet.jpg without a movie')
    parser.add_argument('--browser',default=shutil.which('msedge') or str(
        Path(os.environ.get('ProgramFiles(x86)', 'C:/Program Files (x86)'))/'Microsoft/Edge/Application/msedge.exe'))
    args = parser.parse_args()
    selected = HEROES if args.all else list(dict.fromkeys(args.heroes))
    if not selected or (args.all and args.heroes):
        parser.error('Choose hero IDs or --all')
    for hero in selected:
        if hero not in (*HEROES,'pillager'):
            parser.error(f'Unknown hero {hero}')
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path=args.browser,headless=True,args=[
            '--no-first-run','--force_high_performance_gpu','--use-angle=d3d11',
            '--enable-webgl','--disable-background-timer-throttling',
            '--disable-renderer-backgrounding','--disable-backgrounding-occluded-windows'])
        try:
            page = browser.new_page(viewport={'width':SIZE[0],'height':SIZE[1]},accept_downloads=True)
            page.route('http://**/*',lambda r:r.abort())
            page.route('https://**/*',lambda r:r.abort())
            page.on('pageerror',lambda e:print('Page:',e,flush=True))
            for hero in selected:
                render(page,args.root,hero,args.stills_only)
        finally:
            browser.close()


if __name__ == '__main__':
    main()
