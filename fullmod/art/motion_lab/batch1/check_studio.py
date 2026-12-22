"""Verify first-batch offline studios and compute half-open chapter times in seconds.

py -3.11 -B fullmod/art/motion_lab/batch1/check_studio.py skeleton stray bogged
py -3.11 -B fullmod/art/motion_lab/batch1/check_studio.py --all
"""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import shutil
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from batch1.roster import HEROES, OUT
from batch1.reel import FPS, schedule, sync_playwright

MENU = '#list button[data-id]'
SOURCE = """selector=>({
 hero:data.id,
 order:Array.from(document.querySelectorAll(selector), button=>button.dataset.id),
 loops:data.clips.filter(c=>c.loop).map(c=>c.id),
 clips:data.clips.map(({id,name,fps,frames,contact})=>({id,name,fps,frames,contact}))
})"""
# Compare against the live page's source data, including variations and
# non-skill clips. Do not assume that the library equals the storage order.
PANEL = """([id,full])=>{
 const get=key=>document.getElementById(key);
 const current=document.querySelector('#list button[aria-current=true]');
 if(current?.dataset.id!==id||clip?.id!==id||get('actionName').textContent!==clip.name)
   return 'displayed clip does not match the selected button';
 const box=get('effectCopy');
 if(!box.getClientRects().length||get('details').getAttribute('aria-pressed')!==String(full))
   return 'effect panel or detail switch is not visible/in the expected state';
 const expected=[];
 if(clip.effect){
   const fx=clip.effect;
   expected.push(full?fx.description:fx.summary);
   if(full)for(const variant of fx.variants||[])expected.push(variant.description)
 }else{
   if(['q','w','e','r'].includes(id))return 'primary skill has no description';
   if(id==='attack')expected.push(data.basic);
   if(which>=7&&clip.cue)expected.push(clip.cue);
   if(full||which<7||!clip.cue)expected.push(full?data.passive.description:data.passive.summary)
 }
 if(!expected.every(text=>text&&box.textContent.includes(text)))
   return (full?'full':'short')+' description mismatch: '+box.textContent.slice(0,100);
 return ''
}"""


def chapters(hero, clips, studio):
    # Derive both boundaries from integer frame offsets. A loop can repeat
    # twice and short animations are slowed down by the real movie schedule.
    shots = schedule(hero, clips, studio)
    first = 0
    spans = {}
    for shot in shots:
        stop = first + shot['frames']
        spans[shot['id']] = [first / FPS, stop / FPS]
        first = stop
    return {'chapters': spans, 'frames': first}


def check(browser, hero, root, destination):
    source = root / hero / 'MobArena-Motion.html'
    if not source.is_file():
        raise FileNotFoundError(source)
    errors = []
    page = browser.new_page(viewport={'width':1440,'height':900})
    page.on('pageerror', lambda e: errors.append(str(e)))
    page.on('console', lambda m: errors.append(m.text) if m.type == 'error' else None)
    page.on('requestfailed', lambda r: errors.append(f'{r.failure}: {r.url[:120]}'))
    page.route('https://**/*', lambda r: r.abort())
    page.route('http://**/*', lambda r: r.abort())
    page.set_default_timeout(10_000)
    try:
        page.goto(source.resolve().as_uri())
        page.wait_for_function("typeof clip!=='undefined' && !!clip && document.querySelector('#loading').hidden")
        studio = page.evaluate(SOURCE, MENU)
        clips = studio.pop('clips')
        if studio['hero'] != hero or not clips:
            raise ValueError(f'{hero}: wrong hero or empty clip list')
        back = page.locator('#switchStudio')
        if not back.is_visible() or back.get_attribute('href') != f'../MobArena-Motion.html#{hero}':
            raise ValueError(f'{hero}: broken return link')
        report = chapters(hero, clips, studio)
        buttons = page.locator(MENU)
        for i, action in enumerate(studio['order']):
            buttons.nth(i).click()
            for full in (False, True):
                problem = page.evaluate(PANEL, [action,full])
                if problem:
                    raise ValueError(f'{hero}/{action}: {problem}')
                page.keyboard.press('d')
        page.evaluate('()=>new Promise(resolve=>requestAnimationFrame(()=>resolve(true)))')
        if errors:
            raise RuntimeError(f'{hero}: {errors[:3]}')
    finally:
        page.close()
    destination.mkdir(parents=True, exist_ok=True)
    path = destination / f'view_{hero}.json'
    temp = path.with_suffix('.pending')
    temp.write_text(json.dumps(report, ensure_ascii=False, indent=2), 'utf8')
    temp.replace(path)
    print(f"{hero}: {len(clips)} actions, {report['frames']} frames at {FPS} fps", flush=True)
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('heroes', nargs='*')
    parser.add_argument('--all', action='store_true')
    parser.add_argument('--root', type=Path, default=OUT/'review')
    parser.add_argument('--out', type=Path, default=OUT/'qa')
    parser.add_argument('--browser', default=shutil.which('msedge') or str(
        Path(os.environ.get('ProgramFiles(x86)', 'C:/Program Files (x86)'))/'Microsoft/Edge/Application/msedge.exe'))
    args = parser.parse_args()
    if args.all and args.heroes:
        parser.error('Choose hero IDs or --all')
    selected = list(dict.fromkeys(args.heroes or HEROES))
    if not set(selected) <= set(HEROES):
        parser.error('Unknown hero in batch one')
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(executable_path=args.browser, headless=True, args=[
            '--no-first-run','--force_high_performance_gpu','--use-angle=d3d11','--enable-webgl',
            '--disable-background-timer-throttling','--disable-renderer-backgrounding'])
        try:
            for hero in selected:
                check(browser, hero, args.root, args.out)
        finally:
            browser.close()


if __name__ == '__main__':
    main()
