"""Verify the unified MobArena offline studio in disposable Edge contexts.

    py -3.11 -B fullmod/art/motion_lab/combined/check_release.py
    py -3.11 -B fullmod/art/motion_lab/combined/check_release.py --root ../outputs/MobArena-Motion skeleton pillager bee ender_dragon

Selecting ender_dragon also tests its grounded form. Review files are read-only.
"""
from __future__ import annotations

import argparse
import json
import math
import os
from pathlib import Path
import shutil
import sys
import tempfile
import time
from urllib.parse import urljoin

LAB = Path(__file__).resolve().parents[1]
OUT = LAB.parents[2] / "target/motionlab/combined"
DEFAULT_ROOT = LAB.parents[3] / "outputs" / "MobArena-Motion"
PAGE = "MobArena-Motion.html"
sys.path[:0] = [str(LAB), str(OUT.parent / "tools")]
from batch1.roster import HEROES as FIRST
from batch2.registry import PRIMARY_HEROES as SECOND
from playwright.sync_api import sync_playwright

HEROES = [*FIRST, "pillager", *(s.id for s in SECOND)]
GROUND = "ender_dragon_grounded"
SAMPLES = {"skeleton", "pillager", "bee", GROUND}
MENU = "#list button[data-id]"
READY = """() => typeof clip!=='undefined' && !!clip && document.querySelector('#loading')?.hidden"""
PANEL = """([action,full])=>{
 const get=id=>document.getElementById(id);
 const active=document.querySelectorAll('#list button[aria-current=true]');
 if(active.length!==1||active[0].dataset.id!==action||clip.id!==action||
    get('actionName').textContent!==clip.name)return 'wrong active action or display name';
 if(!Number.isFinite(baseDist)||baseDist<=0||!web.domElement.clientHeight||
    web.getContext().isContextLost())return 'invalid WebGL viewport';
 const panel=get('effectCopy');
 if(!panel.getClientRects().length||get('details').getAttribute('aria-pressed')!==String(full))
    return 'D toggle state or effect panel missing';
 const expected=[];
 if(clip.effect){
    expected.push(full?clip.effect.description:clip.effect.summary);
    if(full)for(const x of clip.effect.variants||[])expected.push(x.description)
 }else{
    if(['q','w','e','r'].includes(action))return 'missing primary skill data';
    if(action==='attack')expected.push(data.basic);
    if(which>=7&&clip.cue)expected.push(clip.cue);
    if(full||which<7||!clip.cue)expected.push(full?data.passive.description:data.passive.summary)
 }
 if(!expected.every(s=>s&&panel.textContent.includes(s)))
    return (full?'detailed':'short')+' text mismatch: '+panel.textContent.slice(0,80);
 return ''
}"""


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def open_page(browser, errors):
    # Each browser.new_page() creates a new non-persistent context, including
    # independent localStorage for JSON round-trip checks.
    page = browser.new_page(viewport={"width": 1440, "height": 900}, accept_downloads=True)
    page.set_default_timeout(12_000)
    page.on("pageerror", lambda exc: errors.append(str(exc)))
    page.on("console", lambda msg: errors.append(msg.text[:600]) if msg.type == "error" else None)

    def request_failed(req):
        # Switching heroes cancels pending media byte ranges on the old page.
        if req.failure == "net::ERR_ABORTED" and req.resource_type == "media":
            return
        errors.append(f"{req.failure}: {req.url[:250]}")

    page.on("requestfailed", request_failed)
    page.route("https://**/*", lambda route: route.abort())
    page.route("http://**/*", lambda route: route.abort())
    return page


def check_gallery(page):
    page.wait_for_selector("#hero-skeleton")
    ids = page.locator("#grid [id^='hero-']").evaluate_all("els=>els.map(e=>e.id.slice(5))")
    require(len(ids) == len(set(ids)) == 52 and set(ids) == set(HEROES),
            f"Roster count={len(ids)}, missing={set(HEROES)-set(ids)}, unexpected={set(ids)-set(HEROES)}")


def hero_id(rig):
    return rig.removesuffix("_grounded")


def hero_page(root, rig, action):
    route = "grounded" if rig == GROUND else "action"
    return (root / "Heroes" / hero_id(rig) / PAGE).as_uri() + f"#{route}/{action}"


def check_link(page, selector, expected):
    anchor = page.locator(selector)
    actual = anchor.get_attribute("href")
    require(anchor.is_visible() and actual and urljoin(page.url, actual) == expected,
            f"{selector}: expected {expected}, got {actual}")


def select_hero(page, root, rig, action):
    hero = hero_id(rig)
    page.click("#hero-" + hero)
    if rig == GROUND:
        page.click("#form")
    require(page.locator("#hero-" + hero).get_attribute("aria-pressed") == "true",
            f"Wrong card selection for {rig}")
    page.locator(f'#skills [data-key="{action.upper()}"]').click()
    check_link(page, "#open", hero_page(root, rig, action))
    page.wait_for_function("""() => {
      const v=document.querySelector('video');
      return v && (v.error || (v.readyState>=2 && v.duration>0))
    }""")
    error = page.evaluate("""()=>{
      const v=document.querySelector('video');
      return v.error?.message||(!document.querySelector('#description')?.textContent.trim()?'no skill text':'')
    }""")
    require(not error, f"{rig}/{action} preview: {error}")
    page.click("#open")


def ready(page, rig, action):
    page.wait_for_function(READY)
    page.wait_for_function("([rig,id])=>key===rig&&data.id===rig&&clip.id===id", arg=[rig, action])
    edition = page.evaluate("studioEdition")
    expected = ("batch1-" if rig in FIRST else "") + hero_id(rig) + "-v1"
    if hero_id(rig) == "ender_dragon":
        expected = "ender_dragon-client-v2"
        require(page.evaluate("data.geometrySource==='client-costume-v1'&&!!data.triangleAtlas"), "Missing client costume")
    require(edition == expected, f"{rig}: changed editor storage edition {edition}, expected {expected}")
    return edition


def check_actions(page, rig):
    state = page.evaluate("""selector=>({
       order:Array.from(document.querySelectorAll(selector),e=>e.dataset.id),
       clips:data.clips.map(c=>c.id)
    })""", MENU)
    order, clips = state["order"], state["clips"]
    require(len(order) == len(clips) == len(set(order)) and set(order) == set(clips),
            f"{rig}: missing or duplicate menu entries")
    require({"idle","move","attack","q","w","e","r"}.issubset(clips), f"{rig}: missing primary actions")
    buttons = page.locator(MENU)
    for idx, name in enumerate(order):
        buttons.nth(idx).click()
        for full in (False, True):
            issue = page.evaluate(PANEL, [name, full])
            require(not issue, f"{rig}/{name}: {issue}")
            page.keyboard.press("d")
    page.evaluate("()=>new Promise(resolve=>requestAnimationFrame(()=>resolve(true)))")
    return len(order)


def export_pose(page, rig, edition):
    page.click("#state-attack")
    page.click("#edit")
    page.click("#lockGrip")
    require(page.locator("#lockGrip").get_attribute("aria-pressed") == "true", "Joint did not lock")
    page.click("#doneEdit")
    page.click("#mark")
    note = f"QA {rig}"
    page.fill("#note", note)
    page.click("#save")
    page.click("#transfer")
    with page.expect_download() as export:
        page.click("#bundle")
    file = export.value
    try:
        raw = file.path().read_bytes()
    finally:
        file.delete()
    package = json.loads(raw)
    label = f"{rig}/attack"
    require(package["format"] == "mobarena-pose-v1" and package["studio"] == edition, "Wrong JSON edition")
    require(package["notes"][label]["comment"] == note, "Note missing from JSON")
    record = package["motions"][label]
    require(record["hero"] == rig and record["action"] == "attack", "Wrong action in JSON")
    locks = record["locks"]
    require(locks and all(1 <= lock["frame"] <= record["frames"] and len(lock["transform"]) == 7
                          and all(math.isfinite(x) for x in lock["transform"]) for lock in locks.values()),
            "Missing or invalid joint lock")
    if rig in {"skeleton", "pillager"}:
        require("weapon" in locks and any(name.endswith("_hand") for name in locks), "Grip pairing incomplete")
    return raw, note


def check_import(browser, errors, url, rig, raw, note):
    fresh = open_page(browser, errors)
    try:
        fresh.goto(url)
        ready(fresh, rig, "attack")
        require(fresh.inner_text("#mark") != "已批注", "Test context was not isolated")
        fresh.set_input_files("#importFile", {"name":"roundtrip.json","mimeType":"application/json","buffer":raw})
        fresh.wait_for_function("document.querySelector('#mark').textContent==='已批注'")
        fresh.reload()
        ready(fresh, rig, "attack")
        fresh.click("#mark")
        require(fresh.input_value("#note") == note, "Imported note was not persisted")
        fresh.click("#cancel")
        fresh.click("#edit")
        require(fresh.locator("#lockGrip").get_attribute("aria-pressed") == "true",
                "Imported pose lock was not persisted")
    finally:
        fresh.close()


def check_rig(browser, page, errors, root, rig, action):
    select_hero(page, root, rig, action)
    edition = ready(page, rig, action)
    hub = (root / PAGE).as_uri()
    check_link(page, "#switchStudio", hub+"#"+rig)
    if hero_id(rig) == "ender_dragon":
        other = "ender_dragon" if rig == GROUND else GROUND
        for form in (other, rig):
            page.click("#dragon")
            ready(page, form, action)
            check_link(page, "#switchStudio", hub+"#"+form)
    count = check_actions(page, rig)
    if rig in SAMPLES:
        raw, note = export_pose(page, rig, edition)
        check_import(browser, errors, hero_page(root, rig, "attack"), rig, raw, note)
    page.click("#switchStudio")
    page.wait_for_selector("#hero-" + hero_id(rig))
    require(page.url == hub+"#"+rig, f"Return route lost {rig}: {page.url}")
    require(page.locator("#hero-" + hero_id(rig)).get_attribute("aria-pressed") == "true",
            f"Returned to wrong hero for {rig}")
    require(not errors, "; ".join(errors[:4]))
    return {"rig": rig, "actions": count, "entry": action, "pose_roundtrip": rig in SAMPLES}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=DEFAULT_ROOT)
    parser.add_argument("heroes", nargs="*")
    parser.add_argument("--all", action="store_true")
    parser.add_argument("--browser", default=shutil.which("msedge") or str(
        Path(os.environ.get("ProgramFiles(x86)", "C:/Program Files (x86)"))/"Microsoft/Edge/Application/msedge.exe"))
    args = parser.parse_args()
    if args.all and args.heroes:
        parser.error("Use --all or hero IDs")
    root = args.root.resolve()
    if not (root / PAGE).is_file():
        parser.error(f"Missing {root / PAGE}")
    selected = list(dict.fromkeys(args.heroes or HEROES))
    if not set(selected) <= set(HEROES) | {GROUND}:
        parser.error(f"Unknown IDs: {set(selected)-set(HEROES)-{GROUND}}")
    rigs = list(dict.fromkeys(r for h in selected for r in ([h,GROUND] if h=="ender_dragon" else [h])))
    OUT.mkdir(parents=True, exist_ok=True)
    report = OUT / ("check_release.json" if not args.heroes else "check_release_sample.json")
    start = time.monotonic()
    result = {"root":str(root), "checked":[], "errors":{}}
    with tempfile.TemporaryDirectory(dir=OUT) as downloads, sync_playwright() as playwright:
        browser = playwright.chromium.launch(executable_path=args.browser, headless=True, downloads_path=downloads,
            args=["--no-first-run","--force_high_performance_gpu","--use-angle=d3d11","--enable-webgl",
                  "--disable-background-timer-throttling","--disable-renderer-backgrounding"])
        try:
            errors = []
            page = open_page(browser, errors)
            page.goto((root/PAGE).as_uri())
            check_gallery(page)
            for index, rig in enumerate(rigs):
                if index and rigs[index-1] in result["errors"]:
                    page.close()
                    errors.clear()
                    page = open_page(browser, errors)
                    page.goto((root/PAGE).as_uri())
                try:
                    row = check_rig(browser,page,errors,root,rig,("q","r")[index%2])
                    result["checked"].append(row)
                    print(f"{rig}: {row['actions']} actions, {row['entry'].upper()} entry" +
                          (", pose JSON imported" if row["pose_roundtrip"] else ""),flush=True)
                except Exception as exc:
                    result["errors"][rig] = [str(exc),*errors[:4]]
                    print(f"{rig}: ERROR {exc} {errors[:4]}",flush=True)
                report.write_text(json.dumps(result,indent=2,ensure_ascii=False),"utf8")
        finally:
            browser.close()
    actions = sum(r["actions"] for r in result["checked"])
    print(f"{len(result['checked'])}/{len(rigs)} forms, {actions} actions, {time.monotonic()-start:.1f}s; {report}")
    if result["errors"]:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
