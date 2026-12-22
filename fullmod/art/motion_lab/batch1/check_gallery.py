"""End-to-end smoke test of the local curator index using a temporary browser profile."""
from pathlib import Path
import os,sys
from reel import OUT,HEROES,sync_playwright
def test(root):
    errors=[]
    with sync_playwright() as p:
        b=p.chromium.launch(executable_path=os.environ['ProgramFiles(x86)']+'/Microsoft/Edge/Application/msedge.exe',headless=True,args=['--force_high_performance_gpu','--use-angle=d3d11'])
        try:
            page=b.new_page(viewport={'width':1440,'height':952})
            page.set_default_timeout(6000)
            page.on('pageerror',lambda e: errors.append(str(e)))
            page.goto((root/'MobArena-Motion.html').resolve().as_uri())
            assert page.locator('.item').count()==len(HEROES)
            page.screenshot(path=str(OUT/'qa/home.png'))
            for h in HEROES:
                page.locator('#hero-'+h).click()
                assert page.evaluate('current.id')==h
                page.wait_for_function('Array.from(document.images).every(i=>i.complete&&i.naturalWidth>0)')
                page.keyboard.press('q')
                page.wait_for_function("v.currentTime>range[0] && !v.paused && v.readyState>=2")
                assert page.locator('#open').get_attribute('href')==h+'/MobArena-Motion.html#action/q'
            page.locator('#find').fill('沼骸')
            assert page.locator('.item').count()==1
            page.locator('#hero-bogged').click()
            page.keyboard.press('r')
            page.wait_for_function('v.currentTime>range[0] && !v.paused && v.readyState>=2')
            assert page.evaluate('range[0] < v.currentTime && v.currentTime < range[1]')
            page.locator('#mark').click()
            page.locator('#open').click()
            page.wait_for_function("typeof clip!=='undefined' && !!clip && document.querySelector('#loading').hidden")
            assert page.evaluate("[key,clip.id]")==['bogged','r']
            page.locator('#edit').click()
            page.locator('#lockGrip').click()
            assert page.locator('#lockGrip').get_attribute('aria-pressed')=='true'
            page.locator('#doneEdit').click()
            page.locator('#switchStudio').click()
            page.wait_for_selector('#hero-bogged.selected')
            assert page.locator('#mark').get_attribute('aria-pressed')=='true'
            page.set_viewport_size({'width':390,'height':815})
            assert page.evaluate('document.body.scrollWidth<=innerWidth')
            page.screenshot(path=str(OUT/'qa/mobile.png'))
            assert not errors,errors
            print('27 hero links, Q previews, search, R deep link, bone lock, return, progress and mobile width passed.')
        finally:
            b.close()
if __name__=='__main__':test(Path(sys.argv[1]) if len(sys.argv)>1 else OUT/'review')
