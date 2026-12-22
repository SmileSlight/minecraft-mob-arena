"""Rebuild both dragon reels, contact sheets, covers and verified chapter tables.

Run with Python 3.11 after generating studio/EnderDragon/MobArena-Motion.html.
All inputs and outputs are staged under target/motionlab/dragon_review.
"""
from __future__ import annotations

import argparse
import base64
from io import BytesIO
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

from PIL import Image

LAB = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(LAB))
from batch2 import batch2_reel as batch
from combined import media
from dragon_review.source import RIGS, TRI_BYTES, bind
from skeleton_reel import FPS, SETUP, SIZE, imageio_ffmpeg, sync_playwright

ROOT = LAB.parents[2] / "target/motionlab/dragon_review"

# A lower camera keeps the downward attack, acid pool and beam in profile.
AIR_ANGLES = {
    "attack": (-68, 16, 5), "attack2": (56, 15, -6), "crit_plasma": (72, 16, -6),
    "q": (-81, 19, 6), "r": (-78, 17, 6), "r_sweep_hold": (84, 15, -8),
    "move": (-52, 19, 9), "idle": (-32, 19, 16), "ready": (-45, 17, 10),
}

# Keep the original review stage, titles and timeline. For the long dragon
# silhouette fit actual triangle vertices at every output frame. A single
# distance and view-space offset per shot prevent pumping during wingbeats.
FIT = r"""
  const body=filtered.filter(o=>o.userData.dragonSurface);
  const triangles=body.reduce((n,o)=>n+o.geometry.attributes.position.count/3,0);
  if(!triangles || triangles!==profile.triangles ||
     body.some(o=>!o.material[0].map.image?.width)) throw Error('Missing game costume or atlas');
  // Widen the pedestal for the landing point of the long airborne beam.
  if(hero==='ender_dragon')base.scale.setScalar(Math.max(base.scale.x,6.7/3.34));
  const parts=body.slice();
  player.traverse(o=>{if(o.isMesh&&o.parent.name.startsWith('fx_'))parts.push(o)});
  const axes=new T.Matrix4(),m=new T.Matrix4(),origin=new T.Vector3();
  function orient(shot,fraction){
    const a=shot.yaw+shot.pan*fraction;
    cam.position.set(Math.cos(shot.el)*Math.sin(a),Math.sin(shot.el),Math.cos(shot.el)*Math.cos(a));
    cam.lookAt(origin);
    axes.makeRotationFromQuaternion(cam.quaternion).transpose();
  }
  function fit(c,shot){
    const t=Math.tan(cam.fov*rad*.5),kx=t*cam.aspect*profile.safeX,ky=t*profile.safeY;
    let left=Infinity,right=-Infinity,bottom=Infinity,top=-Infinity,near=-Infinity;
    const last=shot.frames-shot.hold-1;
    for(let j=shot.at??0;j<=(shot.at??last);j++){
      const f=j/last;
      apply(c,f===1?1:(f*shot.reps)%1);
      orient(shot,f);
      for(const o of parts){
        if(!o.parent.visible)continue;
        const a=o.geometry.attributes.position.array;
        const e=m.multiplyMatrices(axes,o.matrixWorld).elements;
        for(let i=0;i<a.length;i+=3){
          const X=a[i],Y=a[i+1],Z=a[i+2];
          const x=e[0]*X+e[4]*Y+e[8]*Z+e[12],y=e[1]*X+e[5]*Y+e[9]*Z+e[13];
          const z=e[2]*X+e[6]*Y+e[10]*Z+e[14];
          // |x - focusX| <= kx * (distance - z), and likewise for Y.
          left=Math.min(left,x-kx*z);right=Math.max(right,x+kx*z);
          bottom=Math.min(bottom,y-ky*z);top=Math.max(top,y+ky*z);
          near=Math.max(near,z);
        }
      }
    }
    const d=Math.max((right-left)/(2*kx),(top-bottom)/(2*ky),near+.5);
    if(!Number.isFinite(d))throw Error('Invalid silhouette for '+shot.id);
    return {cx:(right+left)/2,focus:(top+bottom)/2,d};
  }
  const stats={triangles,frames:0,left:1,right:-1,bottom:1,top:-1};
  function checkFrame(){
    const view=new T.Matrix4().multiplyMatrices(cam.projectionMatrix,cam.matrixWorldInverse);
    let l=1,r=-1,b=1,t=-1;
    for(const o of parts){
      if(!o.parent.visible)continue;
      const a=o.geometry.attributes.position.array,e=m.multiplyMatrices(view,o.matrixWorld).elements;
      for(let i=0;i<a.length;i+=3){
        const X=a[i],Y=a[i+1],Z=a[i+2],w=e[3]*X+e[7]*Y+e[11]*Z+e[15];
        const x=(e[0]*X+e[4]*Y+e[8]*Z+e[12])/w,y=(e[1]*X+e[5]*Y+e[9]*Z+e[13])/w;
        l=Math.min(l,x);r=Math.max(r,x);b=Math.min(b,y);t=Math.max(t,y);
      }
    }
    if(!(l>=-profile.safeX-.001 && r<=profile.safeX+.001 &&
         b>=profile.lift-profile.safeY-.001 && t<=profile.lift+profile.safeY+.001))
      throw Error('Dragon outside safe frame '+[l,r,b,t]);
    stats.frames++;
    stats.left=Math.min(stats.left,l);stats.right=Math.max(stats.right,r);
    stats.bottom=Math.min(stats.bottom,b);stats.top=Math.max(stats.top,t);
  }
"""

CAMERA = r"""
    orient(shot,fraction);
    cam.position.set(shot.cx,shot.focus,shot.d).applyQuaternion(cam.quaternion);
"""


def stage():
    js = SETUP[:SETUP.index("  function fit(")] + FIT + SETUP[SETUP.index("  const byId="):]
    js = js[:js.index("    const yaw=shot.yaw")] + CAMERA + js[js.index("    web.render(scene,cam);"):]
    hooks = {
        "cam.setViewOffset(W,H,-.018*W,0,W,H);": "cam.zoom=1;cam.setViewOffset(W,H,0,profile.lift*H/2,W,H);",
        "web.render(scene,cam);": "apply(c,u);web.render(scene,cam);checkFrame();",
        "window.reel={plan,paint};": "window.reel={plan,paint,stats};",
    }
    for old, new in hooks.items():
        if js.count(old) != 1:
            raise ValueError(f"Review template changed at {old}")
        js = js.replace(old, new)
    return js


def save_image(path, encoded, dimensions):
    raw = base64.b64decode(encoded)
    with Image.open(BytesIO(raw)) as img:
        if img.size != dimensions:
            raise ValueError(f"{path}: unexpected size {img.size}")
        img.verify()
    path.write_bytes(raw)


def movie(page, hero, path, shots, table):
    page.evaluate("shots=>reel.plan(shots)", shots)
    titles = page.evaluate(media.TITLES_JS, [s["name"] for s in shots])
    masks = Image.open(BytesIO(base64.b64decode(titles))).convert("L")
    temp = path.with_suffix(".writing.mp4")
    cmd = [
        imageio_ffmpeg.get_ffmpeg_exe(), "-y", "-v", "error", "-f", "image2pipe",
        "-framerate", str(FPS), "-vcodec", "mjpeg", "-i", "-", "-an",
        "-vf", "scale=out_color_matrix=bt709:out_range=tv", "-c:v", "libx264",
        "-preset", "veryfast", "-threads", "8", "-crf", "16", "-pix_fmt", "yuv420p",
        "-color_primaries", "bt709", "-color_trc", "bt709", "-colorspace", "bt709",
        "-movflags", "+faststart", str(temp),
    ]
    try:
        with subprocess.Popen(cmd, stdin=subprocess.PIPE,
                              creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)) as proc:
            for i, shot in enumerate(shots):
                for j in range(0, shot["frames"], 8):
                    frames = list(range(j, min(j+8, shot["frames"])))
                    images = page.evaluate("([i,js])=>js.map(j=>reel.paint(i,j))", [i, frames])
                    for img in images:
                        proc.stdin.write(base64.b64decode(img))
        if proc.returncode:
            raise RuntimeError(f"Encoding failed for {hero}")
        stats = page.evaluate("()=>reel.stats")
        if stats["frames"] != table["frames"]:
            raise ValueError(f"Frame coverage mismatch for {hero}")
        result = media.decode(hero, temp, shots, table, masks)
        result["projection"] = stats
        temp.replace(path)
        print(f"{hero} projection: {stats}", flush=True)
        return result
    finally:
        temp.unlink(missing_ok=True)


def render(page, out, hero, stills_only):
    spec = batch.BY_ID[hero]
    grounded = hero.endswith("_grounded")
    stem = "EnderDragonGrounded-Reel" if grounded else "EnderDragon-Reel"
    cover = "Grounded-Cover.jpg" if grounded else "Cover.jpg"
    page.goto((out / "MobArena-Motion.html").as_uri())
    page.wait_for_function("typeof clip!=='undefined' && !!clip && !document.querySelector('#loading').offsetWidth")
    page.evaluate("hero=>load(hero,0)", hero)
    triangles = sum(len(base64.b64decode(b.get("triangles", ""))) // TRI_BYTES for b in bind(hero).values())
    profile = dict(hero=hero, title=spec.name, emblem=spec.emblem, skip=batch.SKIP_REGEX,
                   triangles=triangles, linked=[])

    def setup(size, x, y, lift=0):
        return page.evaluate(stage(), [*size, dict(profile, safeX=x, safeY=y, lift=lift)])

    state = setup((1280, 720), .88, .86)
    clips = state["clips"]
    shots, table = media.timeline(hero, clips)
    print(f"{hero} · {state['gpu']} · {table['frames']} frames", flush=True)
    cid, fraction, yaw, el = media.PORTRAIT[hero] if grounded else ("ready", .64, -39, 16)
    c = next(c for c in clips if c["id"] == cid)
    portrait = dict(id=cid, frames=c["frames"], at=round(fraction*(c["frames"]-1)),
                    yaw=yaw, el=el, pan=0, hold=0, reps=1, rate=1)
    jpeg = page.evaluate("""s=>{reel.plan([s]);return reel.paint(0,s.at,true)
                           .toDataURL('image/jpeg',.97).split(',')[1]}""", portrait)
    save_image(out / cover, jpeg, (1280, 720))
    # Render to the exact aspect of the tiles so the sheet cannot crop either wing.
    setup((438*3, 302*3), .92, .87)
    tiles = batch._pick_sheet_tiles(hero, clips)
    if not grounded:
        for s in shots + tiles:
            if s["id"] in AIR_ANGLES:
                yaw, el, pan = AIR_ANGLES[s["id"]]
                s.update(yaw=yaw, el=el, pan=0 if "at" in s else pan)
    sheet = page.evaluate(batch.SHEET_JS, [tiles, len(clips), FPS, table["frames"]/FPS,
                                          spec.emblem, spec.name, spec.kicker])
    save_image(out / f"{stem}.jpg", sheet, (1878, 1648))
    if not stills_only:
        setup(SIZE, .90, .675, .05)
        return movie(page, hero, out / f"{stem}.mp4", shots, table)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--stills-only", action="store_true")
    parser.add_argument("--test", action="store_true", help="Use only the media_test subdirectory")
    args = parser.parse_args()
    root = ROOT / "media_test" if args.test else ROOT
    media.ROOT = root
    out = root / "studio/EnderDragon"
    (root / "qa").mkdir(parents=True, exist_ok=True)
    edge = shutil.which("msedge") or str(Path(os.environ.get("ProgramFiles(x86)", "C:/Program Files (x86)"))
                                         / "Microsoft/Edge/Application/msedge.exe")
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=edge, headless=True, args=[
            "--no-first-run", "--force_high_performance_gpu", "--use-angle=d3d11",
            "--enable-webgl", "--disable-background-timer-throttling"])
        try:
            page = browser.new_page(viewport=dict(width=SIZE[0], height=SIZE[1]))
            page.route("http://**/*", lambda route: route.abort())
            page.route("https://**/*", lambda route: route.abort())
            audits = [render(page, out, hero, args.stills_only) for hero in RIGS]
        finally:
            browser.close()
    if not args.stills_only:
        (root / "qa/dragon_media.json").write_text(json.dumps(audits, ensure_ascii=False, indent=2)+"\n", "utf8")


if __name__ == "__main__":
    main()
