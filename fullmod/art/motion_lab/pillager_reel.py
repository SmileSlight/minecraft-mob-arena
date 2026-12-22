"""Offline 40 fps Pillager studio reel and camera sheet.

From the project root run python -B fullmod/art/motion_lab/pillager_reel.py
after baking and publishing the studio, or add --sheet-only for a quick proof.
"""
from __future__ import annotations

import argparse
import base64
import os
import shutil
from pathlib import Path

from skeleton_reel import FPS, LAB, run, schedule

DEFAULT = LAB / "pillager-v1"
PROFILE = {
    "hero": "pillager",
    "title": "掠夺者",
    "skip": "arrow|projectile|bolt|tracer|smoke_ball|^fx_(?!burst)|shard",
    "linked": [["hurt", "stun", "death", "revive"],
               ["deploy", "aim", "track", "fire", "finale", "stow"]],
    # Crossbar, angled limbs, nocked quarrel and rear grip.
    "emblem": "M-22 -16L-12 -9H12L22 -16L0 4Z M-3 17L-3 3H3V17Z M0 3V-24M-5 -17L0 -24L5 -17",
}

# Editable camera list. IDs with no explicit shot are included from the
# document in library order, so a new action is never silently omitted.
CAMERAS = {
    #                          yaw, pitch, pan, rate, repetitions
    "attack":                 (-43, 12, 0, 1, 1),
    "hip":                    ( 53, 16, -9, .7, 1),
    "last":                   (-63, 13, 6, .65, 1),
    "reload":                 (-46, 24, 10, .75, 1),
    "barrage":                (-37, 17, 12, 1, 1),
    "idle":                   (-28, 10, 27, 1, 1),
    "ready":                  (-48, 14, 11, 1, 1),
    "inspect":                ( 28, 18, -10, 1, 1),
    "walk":                   ( 35, 11, -9, 1, 2),
    "move":                   (-72, 12, 12, 1, 3),
    "sprint":                 ( 49, 12, -12, 1, 3),
    "strafe_l":               (-26, 17, 0, 1, 2),
    "strafe_r":               (-26, 17, 0, 1, 2),
    "q":                      (-59, 18, 8, .7, 1),
    "w":                      ( 32, 21, -20, .75, 1),
    "e":                      (-68, 15, 5, .65, 1),
    "slide_attack":           ( 41, 18, -13, .7, 1),
    "r":                      (-19, 22, -8, 1, 1),
    "deploy":                 ( -7, 25, 0, .6, 1),
    "aim":                    ( 67, 18, 0, 1, 1),
    "track":                  ( 67, 18, 0, 1, 1),
    "fire":                   ( 67, 18, 0, .65, 1),
    "finale":                 ( 67, 18, 0, .6, 1),
    "stow":                   ( -7, 25, 0, .75, 1),
    "cancel":                 (-34, 23, -9, .7, 1),
    "to_run":                 ( 18, 16, 8, 1, 1),
    "hurt":                   (-36, 12, 0, .65, 1),
    "stun":                   (-36, 12, 0, 1, 1),
    "death":                  (-36, 12, 0, 1, 1),
    "revive":                 (-36, 12, 0, 1, 1),
    "recall":                 ( 31, 15, -20, 1, 1),
    "taunt":                  (-33, 13, 18, 1, 1),
}


def salvo(clip):
    """Read the four firing cues, using timing rather than localized names."""
    contacts = [round(sec * clip["fps"]) for sec in (1.65, 2.45, 3.30, 4.30)]
    marks = {m["frame"]-1 for m in clip.get("marks", [])}
    if not marks.issuperset(contacts) or contacts[-1]>=clip["frames"]:
        raise ValueError(f"Expected four distinct firing marks on R, got {clip['marks']}")
    return contacts


def plan(clips, limit):
    by_id = {c["id"]: c for c in clips}
    if limit and (invalid := set(limit.split(","))-by_id.keys()):
        raise ValueError(f"Unknown actions: {sorted(invalid)}")
    sequence = []
    for name in dict.fromkeys([*CAMERAS, *by_id]):
        if name not in by_id:
            continue
        sequence.append((name, by_id[name]["name"], *CAMERAS.get(name, (-37, 14, 9, 1, 1))))
        if name == "attack":
            sequence.append(("attack", "普攻 · 侧面慢放", -86, 8, 0, .5, 1))
    shots = schedule(clips, limit, sequence)
    for shot in shots:
        if shot["id"] == "r":
            shot["contacts"] = salvo(by_id["r"])
    return shots


def detail_plan(clips, limit):
    # Preload, release and flight use the same three physical meshes as the editor.
    # 40 fps source, including the last frame before the limbs start recoiling.
    take = [
        ('attack', '三联箭头 · 待发', -36, 34, 48, .05, 1),
        ('attack', '三箭离弦 · 散射', -25, 52, -16, .10, 1),
        ('hip', '腰射 · 侧向分离', 42, 39, 15, .10, 1),
    ]
    shots = schedule(clips, limit, take)
    for i, shot in enumerate(shots):
        at = next(c['contact'] for c in clips if c['id']==shot['id'])
        begin, end = (at-4, at) if i == 0 else (at-4, at+6)
        shot.update(detail='arrow',trim=[begin,end],velocity=2.75,
                    radius=(16 if i == 0 else 23),focusY=12.8,
                    frames=round((end-begin)/shot['rate'])+1)
    return shots


# A separate, lossless-in-memory camera pass. Avoid scaling text burned
# into the movie or cropping the hands out of a pre-rendered screenshot.
SHEET = r"""
([tiles, count, fps, seconds, emblem])=>{
  const cols = Math.min(4,Math.max(2,tiles.length)), rows = Math.ceil(tiles.length/cols);
  const tw=438, th=302, cap=54, gap=14, left=42, top=144, rh=th+cap+gap;
  const W=2*left+cols*(tw+gap)-gap, H=top+rows*rh+24;
  const canvas=document.createElement('canvas');canvas.width=W;canvas.height=H;
  const ctx=canvas.getContext('2d',{alpha:false});
  ctx.imageSmoothingEnabled=true;ctx.imageSmoothingQuality='high';
  const ink='#eef3f2', gold='#f4c87d', jade='#8fe6d5', fog='#a8bac6';
  function text(s,x,y,size,color,weight=500,align='left',font='"Microsoft YaHei UI",sans-serif'){
    ctx.fillStyle=color;ctx.textAlign=align;ctx.font=weight+' '+size+'px '+font;
    ctx.fillText(s,x,y)
  }
  function bar(x,y,w,h,c){ctx.fillStyle=c;ctx.fillRect(x,y,w,h)}
  const bg=ctx.createLinearGradient(0,0,W,H);
  bg.addColorStop(0,'#172b38');bg.addColorStop(.44,'#0a1621');bg.addColorStop(1,'#080f18');
  bar(0,0,W,H,bg);
  ctx.save();ctx.translate(72,75);ctx.scale(1.35,1.35);ctx.rotate(-.2);
  ctx.lineWidth=1.8;ctx.strokeStyle=gold;ctx.stroke(new Path2D(emblem));ctx.restore();
  text('M O B   A R E N A     /     M O T I O N   L A B',132,55,17,gold,600,'left','Georgia,serif');
  text('掠夺者',130,108,43,ink,700);
  bar(288,77,2,30,'#41616f');
  text('四膛灾厄连弩',311,104,27,fog,500);
  text(count+' 段动作',W-left,69,26,ink,600,'right');
  text(fps+' FPS    /    '+seconds.toFixed(1)+' s',W-left,104,20,jade,500,'right','Consolas,monospace');
  reel.plan(tiles);
  tiles.forEach((tile,i)=>{
    const img=reel.paint(i,tile.at,true);
    const x=left+(i%cols)*(tw+gap), y=top+Math.floor(i/cols)*rh;
    const width=img.height*tw/th;
    const fill=tile.salvo?gold:jade;
    ctx.drawImage(img,(img.width-width)*.5,0,width,img.height,x,y,tw,th);
    bar(x,y+th,tw,cap,tile.salvo?'#24242a':'#122331');
    bar(x,y+th,4,cap,fill);
    text(tile.tag,x+18,y+th+35,20,fill,600);
    text(tile.title,x+94,y+th+35,22,ink,600);
    text('F '+String(tile.at+1).padStart(3,'0'),x+tw-17,y+th+35,17,fog,500,'right','Consolas,monospace');
    ctx.strokeStyle=tile.salvo?'#9973447d':'#536e8159';ctx.lineWidth=1;
    ctx.strokeRect(x+.5,y+.5,tw-1,th+cap-1);
  });
  return canvas.toDataURL('image/jpeg',.954).split(',')[1];
}
"""


def sheet(page, shots, clips, output):
    by_id = {c["id"]: c for c in clips}
    selected = list(dict.fromkeys(s["id"] for s in shots))
    tiles = []

    def tile(action, yaw, elevation, tag, at=None, title=None):
        record = by_id[action]
        if at is None:
            at = record["contact"] if record["contact"] >= 0 else round(.3*(record["frames"]-1))
        tiles.append(dict(id=action, at=at, title=title or record["name"], tag=tag,
                          yaw=yaw, el=elevation, pan=0, rate=1, reps=1, frames=record["frames"],
                          hold=0, salvo=action=="r"))

    for name, yaw, pitch, tag in [
        ("idle", -22, 11, "01"), ("move", -66, 12, "02"),
        ("attack", -48, 13, "03"), ("reload", 42, 25, "04"),
        ("q", -68, 22, "Q"), ("w", 37, 22, "W"), ("e", -57, 23, "E"),
        ("slide_attack", 44, 14, "E +"),
    ]:
        if name in selected:
            tile(name, yaw, pitch, tag, {"attack":11,"q":18,"w":25,"slide_attack":34}.get(name))
    if "r" in selected:
        for j, (frame, yaw, pitch) in enumerate(zip(salvo(by_id["r"]), [-29, -32, 55, -38], [14, 12, 35, 10])):
            tile("r", yaw, pitch, "R · 0"+str(j+1), frame+1, ("第一炮", "第二炮", "第三炮", "终炮 · 暴击")[j])
    if "barrage" in selected:
        for t, tag, title in ((.04,"A · 1","满膛"),(1.45,"A · 2","半空"),
                              (2.36,"A · 3","火箭就位"),(2.99,"A · 4","四膛打空")):
            tile("barrage",-54,25,tag,round(t*FPS),title)
    if "deploy" in selected and "stow" in selected:
        for action, t, title in (("deploy",.44,"取出套件"),("deploy",.99,"装管拉栓"),
                                  ("stow",.69,"解锁拔出"),("stow",1.1,"抛开套件")):
            tile(action,-6,21,"R",round(t*FPS),title)
    if not tiles:
        for i, name in enumerate(selected):
            tile(name, -36, 14, f"{i+1:02}")
    raw = page.evaluate(SHEET, [tiles, len(selected), FPS, sum(s["frames"] for s in shots)/FPS,
                                PROFILE["emblem"]])
    output.write_bytes(base64.b64decode(raw))
    print(output, flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--html", type=Path, default=DEFAULT / "MobArena-Motion.html")
    parser.add_argument("--output", type=Path, help="Movie path. The camera sheet uses the same stem.")
    parser.add_argument("--sheet-only", action="store_true", help="Render only the camera sheet")
    parser.add_argument("--detail", action="store_true", help="Muzzle close-up of the three-way bolt")
    parser.add_argument("--samples", action="store_true", help="Render a key pose from each shot")
    parser.add_argument("--only", help="Comma-separated clip IDs")
    parser.add_argument("--browser", default=shutil.which("msedge") or
                        str(Path(os.environ.get("ProgramFiles(x86)", "C:/Program Files (x86)"))
                            / "Microsoft/Edge/Application/msedge.exe"))
    args = parser.parse_args()
    if args.output is None:
        args.output = args.html.with_name("Pillager-Scatter.mp4" if args.detail else "Pillager-Reel.mp4")
    run(args, profile=PROFILE, planner=detail_plan if args.detail else plan, sheet=None if args.detail else sheet)
