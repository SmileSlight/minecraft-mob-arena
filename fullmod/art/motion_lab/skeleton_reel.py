"""Render a deterministic 40 fps reel from the local skeleton preview.

From the repository root, use Python 3.11 with playwright and imageio-ffmpeg.
No browser profile, screen recording, server, or live game is involved.
"""
from __future__ import annotations

import argparse
import base64
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

LAB = Path(__file__).resolve().parents[3] / "target" / "motionlab"
sys.path.insert(0, str(LAB / "tools"))
from playwright.sync_api import sync_playwright
import imageio_ffmpeg

DEFAULT = LAB / "skeleton-v2"
FPS = 40
SIZE = (1600, 900)

# One complete animation per edit. Show the primary shot first at tempo,
# then from the side at half speed so finger and arrow separation are legible.
# ID, caption, yaw, elevation, yaw travel, speed, number of cycles
SHOTS = [
    ("attack", "普攻", -41, 10, 0, 1, 1),
    ("attack", "普攻 · 侧面慢放", -88, 6, 0, .5, 1),
    ("attack2", "普攻 · 变式", 39, 15, -10, .65, 1),
    ("crit", "暴击", -64, 12, 7, .6, 1),
    ("idle", "持弓待机", -43, 12, 29, 1, 1),
    ("ready", "战斗待机", -50, 11, 9, 1, 1),
    ("scan", "验弦与索敌", -25, 19, 10, 1, 1),
    ("walk", "持弓行进", -37, 9, 13, 1, 2),
    ("move", "奔跑", -76, 11, 9, 1, 3),
    ("sprint", "冲刺", 45, 10, -15, 1, 3),
    ("strafe_left", "向左移步", -17, 17, 0, 1, 2),
    ("strafe_right", "向右移步", -17, 17, 0, 1, 2),
    ("draw_in", "开弓起手", -71, 22, 0, .7, 1),
    ("aim", "满弓瞄准", -71, 22, 0, 1, 1),
    ("release", "松弦收势", -71, 22, 0, .7, 1),
    ("q", "Q", -26, 36, -7, .65, 1),
    ("w", "W", 27, 14, -17, .75, 1),
    ("guard", "格挡保持", -10, 14, -22, 1, 1),
    ("counter", "格挡反击", -64, 13, 7, .65, 1),
    ("e", "E", -70, 19, 11, .7, 1),
    ("rapid", "滑步后连射", -48, 15, -15, .8, 1),
    ("r", "R", -59, 13, 14, .65, 1),
    ("hit", "受击", -31, 12, 0, .7, 1),
    ("death", "倒地", -31, 12, 0, 1, 1),
    ("respawn", "重组", -31, 12, 0, 1, 1),
    ("recall", "回城", 28, 14, -25, 1, 1),
    ("taunt", "抛颅", -27, 16, 16, 1, 1),
]

# Oblique, then profile or overhead, with the right hand facing the camera.
BOW_REVIEW = [
    ("w", "反弦格挡", -42, 14, -17, .65, 1),
    ("w", "反弦格挡", -104, 25, 14, .5, 1),
    ("ready", "战斗待机", -86, 9, 56, 1, 1),
    ("attack2", "普攻 · 斜射", -39, 13, -6, .5, 1),
    ("attack2", "普攻 · 斜射", -88, 16, 0, .4, 1),
    ("rapid", "滑步后连射", -64, 10, 16, .5, 1),
    ("rapid", "滑步后连射", -89, 46, 0, .5, 1),
]

# Draw an independent canvas. Frames come from the read-back bone tracks
# embedded in the supplied HTML and are sampled by index, never by wall time.
SETUP = r"""
([W,H,profile={}])=>{
  play(false);
  const hero=profile.hero||'skeleton';
  if(key!==hero)throw Error('Expected a '+hero+' preview');
  web.setDrawingBufferSize(W,H,1);
  web.shadowMap.enabled=true;
  for(const o of scene.children)if(o.isPoints&&o.geometry===stars){
    o.material.sizeAttenuation=false;o.material.size=1.4;
    o.material.opacity=.36;o.material.needsUpdate=true
  }
  cam.aspect=W/H;
  cam.fov=27;
  cam.setViewOffset(W,H,-.018*W,0,W,H);
  const canvas=document.createElement('canvas');
  canvas.width=W;canvas.height=H;
  const ctx=canvas.getContext('2d',{alpha:false});
  const sky=ctx.createRadialGradient(W*.56,H*.40,25,W*.50,H*.45,W*.63);
  sky.addColorStop(0,'#24475a');sky.addColorStop(.50,'#112939');sky.addColorStop(1,'#060e18');
  const ink='#eaf3f3', gold='#efc884', teal='#86e1d4';
  function text(s,x,y,size,color,weight=500,align='left',font='"Microsoft YaHei",sans-serif'){
    ctx.font=weight+' '+size+'px '+font;ctx.fillStyle=color;
    ctx.textAlign=align;ctx.fillText(s,x,y)
  }
  function stroke(x,y,u,w,c,l=1){
    ctx.beginPath();ctx.lineWidth=l;ctx.strokeStyle=c;ctx.moveTo(x,y);ctx.lineTo(u,w);ctx.stroke();
  }
  const filtered=[],skip=profile.skip?new RegExp(profile.skip):/arrow|projectile|blade|boomerang|dart|shard/;
  player.traverse(o=>{
    if(!o.isMesh||skip.test(o.parent.name))return;
    if(!o.geometry.boundingBox)o.geometry.computeBoundingBox();filtered.push(o)
  });
  // Never zoom during a shot. Use the union of projected bounds for all
  // animated body parts at all sampled poses, including the bent bow limbs.
  const linked=profile.linked||[['death','respawn','hit']];
  function fit(c,shot){
    const n=Math.max(1,c.frames-1),view=new T.Matrix4(),world=new T.Box3(),b=new T.Box3();
    const ty=Math.tan(cam.fov*rad*.5);
    const eye=1.86;
    const minDist=9.7;
    let d=minDist;
    for(let i=0;i<=n;i++){
      apply(c,i/n);
      for(const o of filtered)world.union(b.copy(o.geometry.boundingBox).applyMatrix4(o.matrixWorld))
    }
    const keep=linked.some(ids=>ids.includes(shot.id));
    const focus=keep?eye:(world.min.y+world.max.y)*.5;
    for(let i=0;i<=n;i++){
      apply(c,i/n);
      for(const delta of [0,.5,1]){
        cam.position.set(Math.cos(shot.el)*Math.sin(shot.yaw+shot.pan*delta),
            focus+Math.sin(shot.el),Math.cos(shot.el)*Math.cos(shot.yaw+shot.pan*delta));
        cam.lookAt(0,focus,0);
        view.makeRotationFromQuaternion(cam.quaternion).transpose().multiply(new T.Matrix4().makeTranslation(0,-focus,0));
        for(const o of filtered){
          b.copy(o.geometry.boundingBox).applyMatrix4(new T.Matrix4().multiplyMatrices(view,o.matrixWorld));
          d=Math.max(d,b.max.z+Math.max(-b.min.x/(.85*cam.aspect),b.max.x/(.82*cam.aspect),
               -b.min.y/.79,b.max.y/.86)/ty)
        }
      }
    }
    return {focus,d}
  }
  const byId=Object.fromEntries(data.clips.map(c=>[c.id,c]));
  let list=[];
  function plan(shots){
    list=shots.map(s=>{
      const sh={...s,yaw:s.yaw*rad,el:s.el*rad,pan:s.pan*rad},c=byId[s.id];
      return {...sh,...fit(c,sh)}
    });
    for(const group of linked){
      const together=list.filter(s=>group.includes(s.id));
      const d=Math.max(...together.map(s=>s.d));
      for(const s of together)s.d=d;
    }
    const draw=list.filter(s=>['draw_in','aim','release'].includes(s.id));
    const common=Math.max(...draw.map(s=>s.d));
    if(draw.length)for(const s of draw){s.d=common;s.focus=draw[0].focus}
    return list.map(s=>[s.id,s.focus,s.d]);
  }
  const digits=n=>String(n).padStart(2,'0');
  function paint(i,j,clean=false){
    const shot=list[i],c=byId[shot.id],fraction=Math.min(j/(shot.frames-shot.hold-1),1),progress=fraction*shot.reps;
    const u=shot.trim ? (shot.trim[0]+(shot.trim[1]-shot.trim[0])*fraction)/(c.frames-1) :
      fraction===1?1:progress%1;
    const at=Math.round(u*(c.frames-1));
    const yaw=shot.yaw+shot.pan*fraction,d=shot.d;
    cam.position.set(d*Math.cos(shot.el)*Math.sin(yaw),shot.focus+d*Math.sin(shot.el),d*Math.cos(shot.el)*Math.cos(yaw));
    cam.lookAt(0,shot.focus,0);
    apply(c,u);
    if(shot.detail){
      // Keep a steady view along the release axis while the stock recoils.
      // Positions are authored in the local frame of the nocked projectile.
      apply(c,c.contact/(c.frames-1));
      const rail=nodes[shot.detail].matrixWorld.clone();
      const travel=Math.max(0,u*(c.frames-1)-c.contact)*shot.velocity;
      const aim=new T.Vector3(0,shot.focusY+travel*.73,0).applyMatrix4(rail);
      const r=shot.radius+travel*.8;
      const eye=new T.Vector3(r*Math.cos(shot.el)*Math.sin(yaw),
        shot.focusY+travel*.73+r*Math.cos(shot.el)*Math.cos(yaw),-r*Math.sin(shot.el));
      cam.position.copy(eye.applyMatrix4(rail));
      cam.up.set(0,0,-1).transformDirection(rail);
      cam.lookAt(aim);
      apply(c,u);
    }
    web.render(scene,cam);
    ctx.fillStyle=sky;ctx.fillRect(0,0,W,H);ctx.drawImage(web.domElement,0,0);
    if(clean)return canvas;
    // Upper caption. Fine linework echoes the markings on the stage.
    ctx.save();ctx.translate(72,72);ctx.rotate(-.20);ctx.lineWidth=2;ctx.strokeStyle=gold;
    if(profile.emblem){
      ctx.stroke(new Path2D(profile.emblem));
    }else{
    ctx.beginPath();ctx.moveTo(-6,-24);ctx.bezierCurveTo(-4,-14,11,-15,10,0);
    ctx.bezierCurveTo(11,15,-4,14,-6,24);ctx.stroke();
    stroke(-6,-24,-19,0,teal,1.4);stroke(-6,24,-19,0,teal,1.4);
    stroke(-20,0,21,0,gold,2);stroke(14,-4,21,0,gold,2);stroke(14,4,21,0,gold,2);
    }
    ctx.restore();
    text('M O B   A R E N A',112,67,17,gold,600,'left','Georgia,serif');
    text((profile.title||'骷髅')+'  /  动作审阅',111,98,22,ink,600);
    text(digits(i+1),W-109,77,31,ink,500,'right','Georgia,serif');
    text('/  '+digits(list.length),W-52,76,20,'#92adb7',500,'right','Georgia,serif');
    // Small cues stay at the edge so neither arm is covered on release.
    const title=!shot.detail&&c.group&&!(shot.id==='attack'&&shot.rate===.5)?c.name:shot.name;
    const group=shot.id.length===1?'技能  '+shot.id.toUpperCase():c.group||'动作';
    const speed=shot.rate===1?'原速':(shot.rate+' ×  慢放');
    const shade=ctx.createLinearGradient(0,H-208,0,H);
    shade.addColorStop(0,'#06111b00');shade.addColorStop(1,'#030914ef');
    ctx.fillStyle=shade;ctx.fillRect(0,H-208,W,208);
    text(group+'     /     '+speed,54,H-125,21,teal,600);
    text(title,51,H-68,41,ink,700);
    const marks=(c.marks||[]).filter(m=>m.frame<=at+1);
    const desc=marks.length?marks[marks.length-1].label:'';
    if(desc)text(desc,W-52,H-102,25,gold,600,'right');
    text('F  '+String(at+1).padStart(3,'0')+'  /  '+String(c.frames).padStart(3,'0'),
         W-52,H-66,20,'#bbd1d9',500,'right','Consolas,monospace');
    const x0=54,x1=W-54,yy=H-34;
    stroke(x0,yy,x1,yy,'#a4b6b645',2);
    stroke(x0,yy,x0+(x1-x0)*u,yy,teal,3);
    for(const frame of shot.contacts||(c.contact>=0?[c.contact]:[])){
      const x=x0+(x1-x0)*frame/(c.frames-1);
      ctx.save();ctx.translate(x,yy);ctx.rotate(Math.PI*.25);ctx.fillStyle=gold;ctx.fillRect(-5,-5,10,10);ctx.restore()
    }
    return canvas.toDataURL('image/jpeg',.963).split(',')[1];
  }
  window.reel={plan,paint};
  return {gpu:glLabel,clips:data.clips.map(c=>({id:c.id,frames:c.frames,fps:c.fps,contact:c.contact,name:c.name,marks:c.marks}))}
}
"""


def schedule(clips, limit, sequence=SHOTS):
    records = {c["id"]: c for c in clips}
    shots = []
    for action, name, yaw, el, pan, rate, reps in sequence:
        if action not in records:
            continue
        c = records[action]
        frames = round((c["frames"] - 1) * reps * FPS / (c["fps"] * rate)) + 1
        hold = round(FPS * .3) if action == 'r' else 0  # Extra beat before the next clip.
        shots.append(dict(id=action, name=name, yaw=yaw, el=el, pan=pan, rate=rate,
                          reps=reps, frames=frames + hold, hold=hold))
    if limit:
        shots = [s for s in shots if s["id"] in limit.split(",")]
    if not shots:
        raise ValueError("No clips selected")
    return shots


def render(page, args, *, profile=None, planner=None, sheet=None):
    page.route("http://**/*", lambda r: r.abort())
    page.route("https://**/*", lambda r: r.abort())
    page.goto(args.html.resolve().as_uri())
    page.wait_for_function("typeof clip!=='undefined' && !!clip && !document.querySelector('#loading').offsetWidth")
    state = page.evaluate(SETUP, [*SIZE,profile or {}])
    shots = (planner(state["clips"], args.only) if planner else
             schedule(state["clips"], args.only, BOW_REVIEW if args.bow_review else SHOTS))
    frames = sum(s["frames"] for s in shots)
    print(f"{state['gpu']} • {len(shots)} shots • {frames/FPS:.2f} seconds", flush=True)
    args.output.parent.mkdir(exist_ok=True, parents=True)
    if sheet:
        sheet(page, shots, state["clips"], args.output.with_suffix(".jpg"))
        if args.sheet_only:
            return
    page.evaluate("shots=>reel.plan(shots)", shots)
    temp = args.output.with_suffix(".writing.mp4")
    if not args.samples:
        ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
        command = [ffmpeg, "-y", "-v", "error", "-f", "image2pipe", "-framerate", str(FPS),
                   "-vcodec", "mjpeg", "-i", "-", "-an", "-vf", "scale=out_color_matrix=bt709:out_range=tv",
                   "-c:v", "libx264", "-preset", "veryfast", "-threads", "8", "-crf", "16",
                   "-pix_fmt", "yuv420p", "-color_primaries", "bt709", "-color_trc", "bt709",
                   "-colorspace", "bt709", "-movflags", "+faststart", str(temp)]
        encoder = subprocess.Popen(command, stdin=subprocess.PIPE)
    started = time.monotonic()
    try:
        for i, s in enumerate(shots):
            clip = next(c for c in state["clips"] if c["id"] == s["id"])
            f = clip["contact"] / (clip["frames"] - 1) if clip["contact"] >= 0 else .25
            sample = round((s["frames"] - s["hold"] - 1) * f / s["reps"])
            indexes = [sample] if args.samples else range(s["frames"])
            for offset in range(0, len(indexes), 6):
                batch = list(indexes[offset:offset+6])
                images = page.evaluate("([i,js])=>js.map(j=>reel.paint(i,j))", [i, batch])
                for j, image in zip(batch, images):
                    raw = base64.b64decode(image)
                    if args.samples:
                        (args.output.parent / f"reel-{i+1:02}-{s['id']}.jpg").write_bytes(raw)
                    else:
                        if not sheet and s["id"] == "attack" and s["rate"] == .5 and j == sample:
                            args.output.with_suffix(".jpg").write_bytes(raw)
                        encoder.stdin.write(raw)
            print(i+1, s["id"], f"{time.monotonic()-started:.1f}s", flush=True)
    finally:
        if not args.samples:
            encoder.stdin.close()
            if encoder.wait():
                raise RuntimeError("Video encoding failed")
    if not args.samples:
        temp.replace(args.output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--html", type=Path, default=DEFAULT / "MobArena-Motion.html")
    parser.add_argument("--output", type=Path)
    parser.add_argument("--bow-review", action="store_true", help="Review the four bow and hand corrections")
    parser.add_argument("--samples", action="store_true", help="Only render the key pose from each shot")
    parser.add_argument("--only", help="Comma-separated clip IDs for a short render")
    parser.add_argument("--browser", default=shutil.which("msedge") or
                        str(Path(os.environ.get("ProgramFiles(x86)", "C:/Program Files (x86)"))
                            / "Microsoft/Edge/Application/msedge.exe"))
    args = parser.parse_args()
    if args.output is None:
        args.output = DEFAULT / ("Skeleton-Bow.mp4" if args.bow_review else "Skeleton-Reel.mp4")
    run(args)


def run(args, **options):
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path=args.browser, headless=True, args=[
            "--no-first-run", "--force_high_performance_gpu", "--use-angle=d3d11",
            "--enable-webgl", "--disable-background-timer-throttling",
        ])
        try:
            page = browser.new_page(viewport={"width": SIZE[0], "height": SIZE[1]})
            render(page, args, **options)
        finally:
            browser.close()


if __name__ == "__main__":
    main()
