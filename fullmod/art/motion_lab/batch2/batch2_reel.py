"""GPU WebGL deterministic 40 fps video reel & lossless contact-sheet renderer for Batch 2.

Reuses a single headless Edge browser across heroes so rendering all 24 heroes (25 rigs) is fast.
Outputs per hero into ../outputs/MobArena-Motion/Batch2/<HeroFolder>/:
  - <HeroFolder>-Reel.mp4   (1600x900 40 FPS H.264 bt709)
  - <HeroFolder>-Reel.jpg   (High-res multi-tile keyframe contact sheet)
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

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from registry import BY_ID, OUTPUT_ROOT, RIG_IDS, TOOLS_DIR

sys.path.insert(0, str(TOOLS_DIR))
from playwright.sync_api import sync_playwright
import imageio_ffmpeg

from skeleton_reel import FPS, SETUP, SIZE, schedule

SKIP_REGEX = "arrow|projectile|blade|boomerang|dart|shard|^fx_|^bolt_|^smoke_ball$"

SHEET_JS = r"""
([tiles, count, fps, seconds, emblem, title, subtitle])=>{
  const cols = 4, rows = Math.ceil(tiles.length/cols);
  const tw=438, th=302, cap=54, gap=14, left=42, top=144, rh=th+cap+gap;
  const W=2*left+cols*(tw+gap)-gap, H=top+rows*rh+24;
  const canvas=document.createElement('canvas');canvas.width=W;canvas.height=H;
  const ctx=canvas.getContext('2d',{alpha:false});
  ctx.imageSmoothingEnabled=true;ctx.imageSmoothingQuality='high';
  const ink='#eef3f2', gold='#f4c87d', jade='#8fe6d5', fog='#a8bac6';
  function text(s,x,y,size,color,weight=500,align='left',font='"Microsoft YaHei UI",sans-serif'){
    ctx.fillStyle=color;ctx.textAlign=align;ctx.font=weight+' '+size+'px '+font;
    ctx.fillText(s,x,y);
  }
  function bar(x,y,w,h,c){ctx.fillStyle=c;ctx.fillRect(x,y,w,h)}
  const bg=ctx.createLinearGradient(0,0,W,H);
  bg.addColorStop(0,'#172b38');bg.addColorStop(.44,'#0a1621');bg.addColorStop(1,'#080f18');
  bar(0,0,W,H,bg);
  ctx.save();ctx.translate(72,75);ctx.scale(1.32,1.32);ctx.rotate(-.12);
  ctx.lineWidth=1.8;ctx.strokeStyle=gold;ctx.stroke(new Path2D(emblem));ctx.restore();
  text('M O B   A R E N A     /     M O T I O N   L A B   ·   B A T C H   2',132,55,16,gold,600,'left','Georgia,serif');
  text(title,130,108,42,ink,700);
  const titleW=ctx.measureText(title).width;
  bar(150+titleW,77,2,30,'#41616f');
  text(subtitle,172+titleW,104,25,fog,500);
  text(count+' 段动作',W-left,69,26,ink,600,'right');
  text(fps+' FPS    /    '+seconds.toFixed(1)+' s',W-left,104,20,jade,500,'right','Consolas,monospace');
  reel.plan(tiles);
  tiles.forEach((tile,i)=>{
    const img=reel.paint(i,tile.at,true);
    const x=left+(i%cols)*(tw+gap), y=top+Math.floor(i/cols)*rh;
    const width=img.height*tw/th;
    const accent=tile.gold?gold:jade;
    ctx.drawImage(img,(img.width-width)*.5,0,width,img.height,x,y,tw,th);
    bar(x,y+th,tw,cap,tile.gold?'#24242a':'#122331');
    bar(x,y+th,4,cap,accent);
    text(tile.tag,x+16,y+th+35,19,accent,600);
    text(tile.title.slice(0,11),x+84,y+th+35,21,ink,600);
    text('F '+String(tile.at+1).padStart(3,'0'),x+tw-16,y+th+35,16,fog,500,'right','Consolas,monospace');
    ctx.strokeStyle=tile.gold?'#9973447d':'#536e8159';ctx.lineWidth=1;
    ctx.strokeRect(x+.5,y+.5,tw-1,th+cap-1);
  });
  return canvas.toDataURL('image/jpeg',.95).split(',')[1];
}
"""


def _camera_for_clip(rig_id: str, cid: str) -> tuple[float, float, float, float, int]:
    """Return (yaw, pitch, pan, rate, reps) tailored by archetype & clip role."""
    spec = BY_ID[rig_id]
    is_dragon = rig_id.startswith("ender_dragon")
    base_el = 26 if rig_id == "ender_dragon" else 18 if spec.archetype in ("winged", "arthropod", "segmented") else 14
    if cid == "idle":
        return (-32, base_el, 22, 1.0, 1)
    if cid in ("ready", "inspect", "prowl", "perch_idle"):
        return (-46, base_el + 2, 12, 1.0, 1)
    if cid in ("walk", "glide_slow"):
        return (36, base_el - 1, -10, 1.0, 2)
    if cid == "move":
        return (-68, base_el, 10, 1.0, 2)
    if cid in ("sprint", "sprint_dive", "sprint_prowl", "climb_wall"):
        return (52, base_el, -12, 1.0, 2)
    if cid.startswith(("strafe", "bank", "turn")):
        return (-22, base_el + 4, 0, 1.0, 2)
    if cid == "attack":
        return (-46, base_el + 1, 6, 0.85, 1)
    if cid in ("attack2", "crit", "crit_plasma", "crit_rend", "empowered"):
        return (44, base_el + 2, -8, 0.80, 1)
    if cid == "q" or cid.startswith("q_"):
        return (-58, base_el + 4, 8, 0.80, 1)
    if cid == "w" or cid.startswith("w_"):
        return (34, base_el + 5, -12, 0.85, 1)
    if cid == "e" or cid.startswith("e_"):
        return (-64, base_el + 4, 8, 0.80, 1)
    if cid == "r" or cid.startswith("r_"):
        return (-28 if not is_dragon else -40, base_el + 6, 12, 0.90, 1)
    if cid in ("hurt", "stun", "death", "respawn"):
        return (-36, base_el + 1, 0, 1.0, 1)
    if cid in ("recall", "taunt"):
        return (28, base_el + 2, -16, 1.0, 1)
    return (-38, base_el + 2, 10, 0.95, 1)


def _plan_shots(rig_id: str, clips: list[dict], limit: str | None) -> list[dict]:
    seq = []
    for c in clips:
        cid = c["id"]
        yaw, el, pan, rate, reps = _camera_for_clip(rig_id, cid)
        seq.append((cid, c["name"], yaw, el, pan, rate, reps))
    return schedule(clips, limit, seq)


def _pick_sheet_tiles(rig_id: str, clips: list[dict]) -> list[dict]:
    by_id = {c["id"]: c for c in clips}
    preferred = [
        ("idle", "待机"), ("move", "移动"), ("attack", "普攻"), ("crit", "强化"),
        ("q", "Q"), ("w", "W"), ("e", "E"), ("r", "R"),
    ]
    # Add up to 8 signature extra clips to fill a rich 12- or 16-tile contact sheet
    extras = [c["id"] for c in clips if c["id"] not in {p[0] for p in preferred}]
    chosen = []
    used = set()
    for cid, tag in preferred:
        if cid in by_id:
            chosen.append((cid, tag))
            used.add(cid)
    # Prioritize signature skills/variants, passive, sprint, death, recall, taunt
    priority_keys = ("attack2", "passive", "sprint", "q_", "w_", "e_", "r_", "death", "respawn", "recall", "taunt", "ready", "hurt")
    ordered_extras = sorted(
        extras,
        key=lambda x: next((i for i, k in enumerate(priority_keys) if x == k or x.startswith(k)), 99),
    )
    target_total = 16 if len(clips) >= 16 else 12
    for cid in ordered_extras:
        if len(chosen) >= target_total:
            break
        tag = (
            "P" if cid.startswith("passive") else
            "Q+" if cid.startswith("q_") else
            "W+" if cid.startswith("w_") else
            "E+" if cid.startswith("e_") else
            "R+" if cid.startswith("r_") else
            f"{len(chosen) + 1:02d}"
        )
        chosen.append((cid, tag))
        used.add(cid)

    tiles = []
    for cid, tag in chosen:
        rec = by_id[cid]
        yaw, el, _, _, _ = _camera_for_clip(rig_id, cid)
        at = rec["contact"] if rec["contact"] >= 0 else round(0.32 * (rec["frames"] - 1))
        if cid == "death":
            at = round(0.82 * (rec["frames"] - 1))
        elif cid == "respawn":
            at = round(0.45 * (rec["frames"] - 1))
        tiles.append(dict(
            id=cid,
            at=max(0, min(rec["frames"] - 1, at)),
            title=rec["name"],
            tag=tag,
            yaw=yaw,
            el=el,
            pan=0,
            rate=1,
            reps=1,
            frames=rec["frames"],
            hold=0,
            gold=cid in ("r", "q", "w", "e") or cid.startswith(("r_", "passive")),
        ))
    return tiles


def render_rig(page, rig_id: str, sheet_only: bool = False, only: str | None = None) -> None:
    spec = BY_ID[rig_id]
    out_dir = OUTPUT_ROOT / spec.folder
    html_path = out_dir / "MobArena-Motion.html"
    stem = "EnderDragonGrounded-Reel" if rig_id == "ender_dragon_grounded" else f"{spec.folder}-Reel"
    mp4_path = out_dir / f"{stem}.mp4"
    jpg_path = out_dir / f"{stem}.jpg"

    page.goto(html_path.resolve().as_uri())
    page.wait_for_function("typeof clip!=='undefined' && !!clip && !document.querySelector('#loading').offsetWidth")
    if rig_id == "ender_dragon_grounded":
        page.evaluate("()=>load('ender_dragon_grounded', 0)")
        page.wait_for_function("key==='ender_dragon_grounded' && !!clip && !document.querySelector('#loading').offsetWidth")

    profile = {
        "hero": rig_id,
        "title": spec.name,
        "skip": SKIP_REGEX,
        "linked": [["hurt", "stun", "death", "respawn"]],
        "emblem": spec.emblem,
    }
    state = page.evaluate(SETUP, [*SIZE, profile])
    shots = _plan_shots(rig_id, state["clips"], only)
    total_frames = sum(s["frames"] for s in shots)
    print(f"[GPU]    {rig_id:<22} | {state['gpu']} | {len(shots)} shots | {total_frames / FPS:.1f}s", flush=True)

    # Render lossless-in-memory keyframe contact sheet
    tiles = _pick_sheet_tiles(rig_id, state["clips"])
    raw_jpg = page.evaluate(
        SHEET_JS,
        [tiles, len(state["clips"]), FPS, total_frames / FPS, spec.emblem, spec.name, spec.kicker],
    )
    jpg_path.write_bytes(base64.b64decode(raw_jpg))
    print(f"[SHEET]  {jpg_path}", flush=True)
    if sheet_only:
        return

    # Render full 40 FPS MP4 via WebGL -> ffmpeg
    page.evaluate("shots=>reel.plan(shots)", shots)
    temp = mp4_path.with_suffix(".writing.mp4")
    ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
    cmd = [
        ffmpeg, "-y", "-v", "error", "-f", "image2pipe", "-framerate", str(FPS),
        "-vcodec", "mjpeg", "-i", "-", "-an",
        "-vf", "scale=out_color_matrix=bt709:out_range=tv",
        "-c:v", "libx264", "-preset", "veryfast", "-threads", "8", "-crf", "16",
        "-pix_fmt", "yuv420p", "-color_primaries", "bt709", "-color_trc", "bt709",
        "-colorspace", "bt709", "-movflags", "+faststart", str(temp),
    ]
    encoder = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    t0 = time.monotonic()
    try:
        for i, shot in enumerate(shots):
            indexes = list(range(shot["frames"]))
            for offset in range(0, len(indexes), 8):
                batch = indexes[offset : offset + 8]
                images = page.evaluate("([i,js])=>js.map(j=>reel.paint(i,j))", [i, batch])
                for img in images:
                    encoder.stdin.write(base64.b64decode(img))
        encoder.stdin.close()
        if encoder.wait() != 0:
            raise RuntimeError(f"ffmpeg failed for {rig_id}")
        temp.replace(mp4_path)
        print(
            f"[MP4]    {mp4_path} ({mp4_path.stat().st_size / (1024 * 1024):.1f} MB, {time.monotonic() - t0:.1f}s)",
            flush=True,
        )
    except Exception:
        if encoder.stdin and not encoder.stdin.closed:
            encoder.stdin.close()
        encoder.wait()
        if temp.exists():
            temp.unlink()
        raise


def main() -> None:
    parser = argparse.ArgumentParser(description="Batch 2 GPU reel & contact-sheet renderer")
    parser.add_argument("rigs", nargs="*", help="Rig IDs (default: all 25)")
    parser.add_argument("--sheet-only", action="store_true", help="Render only keyframe JPG sheets")
    parser.add_argument("--only", help="Comma-separated clip IDs for quick render")
    parser.add_argument(
        "--browser",
        default=shutil.which("msedge")
        or str(Path(os.environ.get("ProgramFiles(x86)", "C:/Program Files (x86)")) / "Microsoft/Edge/Application/msedge.exe"),
    )
    args = parser.parse_args()

    rigs = []
    for n in args.rigs or RIG_IDS:
        if n == "ender_dragon" and args.rigs and "ender_dragon_grounded" not in args.rigs:
            rigs.extend(["ender_dragon", "ender_dragon_grounded"])
        elif n in BY_ID:
            rigs.append(n)
        else:
            raise SystemExit(f"Unknown rig: {n}")
    rigs = list(dict.fromkeys(rigs))

    with sync_playwright() as p:
        browser = p.chromium.launch(
            executable_path=args.browser,
            headless=True,
            args=[
                "--no-first-run",
                "--force_high_performance_gpu",
                "--use-angle=d3d11",
                "--enable-webgl",
                "--disable-background-timer-throttling",
            ],
        )
        try:
            page = browser.new_page(viewport={"width": SIZE[0], "height": SIZE[1]})
            page.route("http://**/*", lambda r: r.abort())
            page.route("https://**/*", lambda r: r.abort())
            for rig_id in rigs:
                render_rig(page, rig_id, sheet_only=args.sheet_only, only=args.only)
        finally:
            browser.close()


if __name__ == "__main__":
    main()
