"""Shared kinematics, procedural FX prop builders, seam enforcement, and clip assembly for Batch 2."""
from __future__ import annotations

import json
import math
from math import asin, atan2, cos, degrees, hypot, pi, radians, sin, sqrt, tau
from pathlib import Path
import sys

MOTION_LAB_DIR = Path(__file__).resolve().parents[1]
if str(MOTION_LAB_DIR) not in sys.path:
    sys.path.insert(0, str(MOTION_LAB_DIR))

from compose import ASSETS, DATA, build as build_base_rig, quat
from weapons import _block, _bone, _taper

FPS = 40
HIDE = (0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.001, 0.001, 0.001)
REST_TRACK = [0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 1.0, 1.0, 1.0]


# ---------------------------------------------------------------------------
# Easing & envelope primitives
# ---------------------------------------------------------------------------
def clamp(x: float, lo: float = 0.0, hi: float = 1.0) -> float:
    return lo if x < lo else hi if x > hi else x


def smooth(u: float) -> float:
    u = clamp(u)
    return u * u * (3.0 - 2.0 * u)


def smoother(u: float) -> float:
    u = clamp(u)
    return u * u * u * (u * (6.0 * u - 15.0) + 10.0)


def ramp(t: float, a: float, b: float) -> float:
    if b <= a:
        return 1.0 if t >= b else 0.0
    return smooth((t - a) / (b - a))


def pulse(t: float, a: float, peak: float, b: float) -> float:
    if t <= a or t >= b:
        return 0.0
    return smooth((t - a) / max(1e-6, peak - a)) if t < peak else smooth((b - t) / max(1e-6, b - peak))


def window(t: float, a: float, b: float, c: float, d: float) -> float:
    if t <= a or t >= d:
        return 0.0
    return ramp(t, a, b) * (1.0 - ramp(t, c, d))


def arc(t: float, a: float, b: float) -> float:
    if b <= a:
        return 0.0
    u = (t - a) / (b - a)
    return max(0.0, 4.0 * u * (1.0 - u))


def mix(a, b, w: float):
    if isinstance(a, (int, float)):
        return a + (b - a) * w
    return [x + (y - x) * w for x, y in zip(a, b)]


# ---------------------------------------------------------------------------
# 3D vector & XYZ Euler rotation helpers (matching CONTRACT.md: Rz @ Ry @ Rx)
# ---------------------------------------------------------------------------
def rot(x: float = 0.0, y: float = 0.0, z: float = 0.0):
    rx, ry, rz = radians(x), radians(y), radians(z)
    cx, sx = cos(rx), sin(rx)
    cy, sy = cos(ry), sin(ry)
    cz, sz = cos(rz), sin(rz)
    return (
        (cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx),
        (sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx),
        (-sy, cy * sx, cy * cx),
    )


def angles(m):
    return [
        degrees(atan2(m[2][1], m[2][2])),
        degrees(asin(clamp(-m[2][0], -1.0, 1.0))),
        degrees(atan2(m[1][0], m[0][0])),
    ]


def inv(m):
    return tuple(zip(*m))


def dot(a, b) -> float:
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def apply_mat(m, v):
    return [dot(row, v) for row in m]


def compose_mat(a, b):
    cols = inv(b)
    return tuple(tuple(dot(row, col) for col in cols) for row in a)


def add(a, b):
    return [x + y for x, y in zip(a, b)]


def sub(a, b):
    return [x - y for x, y in zip(a, b)]


def mul(a, s: float):
    return [x * s for x in a]


def pivot_pose(px: float, py: float, pz: float, pitch: float, yaw: float, roll: float,
               dx: float = 0.0, dy: float = 0.0, dz: float = 0.0):
    """Rotate about (px, py, pz) in bone-local coordinates and add translation (dx, dy, dz)."""
    m = rot(pitch, yaw, roll)
    rx, ry, rz = apply_mat(m, (px, py, pz))
    return [pitch, yaw, roll, dx + px - rx, dy + py - ry, dz + pz - rz]


def normalize_val(val):
    v = list(val)
    n = len(v)
    if n == 3:
        return v + [0.0, 0.0, 0.0, 1.0, 1.0, 1.0]
    if n == 6:
        return v + [1.0, 1.0, 1.0]
    if n == 9:
        return v
    raise ValueError(f"Invalid pose tuple length {n}: {val}")


def blend_poses(pose_a: dict, pose_b: dict, w: float, skip_fx: bool = True) -> dict:
    """Smoothly blend two pose dicts using shortest-arc quaternion slerp for rotations."""
    if w <= 0.0:
        return {k: list(v) for k, v in pose_a.items()}
    if w >= 1.0:
        return {k: list(v) for k, v in pose_b.items()}
    out = {}
    keys = set(pose_a) | set(pose_b)
    for k in keys:
        if skip_fx and k.startswith("fx_"):
            if k in pose_b:
                out[k] = list(pose_b[k])
            elif k in pose_a:
                out[k] = list(pose_a[k])
            continue
        va = normalize_val(pose_a.get(k, (0.0, 0.0, 0.0)))
        vb = normalize_val(pose_b.get(k, (0.0, 0.0, 0.0)))
        qa = quat(*va[:3])
        qb = quat(*vb[:3])
        if sum(x * y for x, y in zip(qa, qb)) < 0.0:
            qb = [-x for x in qb]
        qm = [x + (y - x) * w for x, y in zip(qa, qb)]
        norm = sqrt(sum(x * x for x in qm)) or 1.0
        qx, qy, qz, qw = (x / norm for x in qm)
        m = (
            (1.0 - 2.0 * (qy * qy + qz * qz), 2.0 * (qx * qy - qw * qz), 2.0 * (qx * qz + qw * qy)),
            (2.0 * (qx * qy + qw * qz), 1.0 - 2.0 * (qx * qx + qz * qz), 2.0 * (qy * qz - qw * qx)),
            (2.0 * (qx * qz - qw * qy), 2.0 * (qy * qz + qw * qx), 1.0 - 2.0 * (qx * qx + qy * qy)),
        )
        # Note: compose.quat builds Rz @ Ry @ Rx, convert quaternion back to matrix matching rot().
        # Let's verify sign: in compose.quat:
        # q = (sx*cy*cz - cx*sy*sz, cx*sy*cz + sx*cy*sz, cx*cy*sz - sx*sy*cz, cx*cy*cz + sx*sy*sz)
        # Standard right-handed rotation matrix from (qx,qy,qz,qw) matches rot(x,y,z) directly!
        eul = angles(m)
        out[k] = [
            eul[0], eul[1], eul[2],
            va[3] + (vb[3] - va[3]) * w,
            va[4] + (vb[4] - va[4]) * w,
            va[5] + (vb[5] - va[5]) * w,
            max(0.001, va[6] + (vb[6] - va[6]) * w),
            max(0.001, va[7] + (vb[7] - va[7]) * w),
            max(0.001, va[8] + (vb[8] - va[8]) * w),
        ]
    return out


# ---------------------------------------------------------------------------
# Procedural 3D FX / skill-entity bone builders
# All FX bones start with "fx_" so review.html auto-hides them when scale <= 0.0011,
# excludes them from camera fitting, and renders fx_flash_*/fx_cinder_*/fx_burst unlit.
# ---------------------------------------------------------------------------
def init_fx(bones: dict, pose: dict) -> None:
    """Initialize all fx_* bones to HIDE before populating active effects."""
    for name in bones:
        if name.startswith("fx_"):
            pose[name] = HIDE


def fx_emit(pose: dict, name: str, pos=(0.0, 0.0, 0.0), rot_deg=(0.0, 0.0, 0.0),
            size: float = 1.0, scale=(1.0, 1.0, 1.0)) -> None:
    key = name if name.startswith("fx_") else "fx_" + name
    if size <= 0.0012:
        pose[key] = HIDE
        return
    pose[key] = [
        float(rot_deg[0]), float(rot_deg[1]), float(rot_deg[2]),
        float(pos[0]), float(pos[1]), float(pos[2]),
        max(0.001, float(size * scale[0])),
        max(0.001, float(size * scale[1])),
        max(0.001, float(size * scale[2])),
    ]


def add_burst(bones: dict, name: str = "fx_burst", core: str = "#fff2b5",
              outer: str = "#f57c2cd0", radius: float = 3.8, parent: str = "root",
              offset=(0.0, 0.0, 0.0)):
    parts = _bone(bones, name, parent, offset)
    for i in range(7):
        a = i * tau / 7.0
        tip = (cos(a) * radius, sin(a) * radius * 0.85, ((i % 3) - 1) * radius * 0.45)
        _taper(parts, outer, (0, 0, 0), tip, radius * 0.24, 0.06)
        _taper(parts, core, (0, 0, 0), tuple(v * 0.72 for v in tip), radius * 0.28, 0.03)
    return parts


def add_flash(bones: dict, name: str, core: str, edge: str, radius: float = 3.0,
              parent: str = "root", offset=(0.0, 0.0, 0.0)):
    parts = _bone(bones, name, parent, offset)
    _taper(parts, core, (0, 0, 0.4), (0, 0, -radius * 1.3), radius * 0.36, 0.05)
    _taper(parts, edge, (0, 0, 0.1), (0, 0, -radius * 1.9), radius * 0.52, 0.03)
    for i in range(4):
        a = i * tau / 4.0 + 0.5
        cx, cy = cos(a), sin(a)
        _taper(parts, edge, (cx * 0.3, cy * 0.3, -0.2), (cx * radius * 0.75, cy * radius * 0.75, -radius * 0.85),
               radius * 0.18, 0.03)
    return parts


def add_orb(bones: dict, name: str, core: str, rim: str, radius: float = 2.4,
            parent: str = "root", offset=(0.0, 0.0, 0.0)):
    parts = _bone(bones, name, parent, offset)
    s = radius * 1.45
    _block(parts, core, 0, 0, 0, s, s, s)
    _block(parts, rim, 0, 0, 0, s * 1.24, s * 0.76, s * 0.76)
    _block(parts, rim, 0, 0, 0, s * 0.76, s * 1.24, s * 0.76)
    _block(parts, rim, 0, 0, 0, s * 0.76, s * 0.76, s * 1.24)
    return parts


def add_ring(bones: dict, name: str, main: str, rim: str, radius: float = 9.0,
             segs: int = 8, thick: float = 1.2, height: float = 0.55,
             parent: str = "root", offset=(0.0, 0.0, 0.0)):
    parts = _bone(bones, name, parent, offset)
    for i in range(segs):
        a0 = i * tau / segs
        a1 = (i + 1) * tau / segs
        p0 = (cos(a0) * radius, 0.0, sin(a0) * radius)
        p1 = (cos(a1) * radius, 0.0, sin(a1) * radius)
        _taper(parts, main if i % 2 == 0 else rim, p0, p1, thick, thick)
    _block(parts, rim, 0, -height * 0.3, 0, radius * 0.4, height, radius * 0.4)
    return parts


def add_beam(bones: dict, name: str, core: str, outer: str, length: float = 26.0,
             width: float = 1.4, parent: str = "root", offset=(0.0, 0.0, 0.0)):
    """Beam extending forward along -Z from local origin."""
    parts = _bone(bones, name, parent, offset)
    _taper(parts, core, (0, 0, 0), (0, 0, -length), width * 0.75, width * 0.42)
    _taper(parts, outer, (0, 0, 0), (0, 0, -length * 1.04), width * 1.28, width * 0.85)
    return parts


def add_pillar(bones: dict, name: str, main: str, accent: str, width: float = 2.6,
               height: float = 14.0, parent: str = "root", offset=(0.0, 0.0, 0.0)):
    """Vertical pillar rising upward (-Y) from ground origin."""
    parts = _bone(bones, name, parent, offset)
    _block(parts, main, 0, -height * 0.5, 0, width, height, width)
    _taper(parts, accent, (0, -height * 0.85, 0), (0, -height * 1.18, 0), width * 1.15, width * 0.12)
    _block(parts, accent, 0, -height * 0.12, 0, width * 1.25, height * 0.16, width * 1.25)
    return parts


def add_slash(bones: dict, name: str, core: str, outer: str, span: float = 11.0,
              parent: str = "root", offset=(0.0, 0.0, 0.0)):
    """Curved claw/blade crescent facing forward (-Z)."""
    parts = _bone(bones, name, parent, offset)
    pts = [
        (-span * 0.8, 0.0, span * 0.15),
        (-span * 0.4, 0.0, -span * 0.35),
        (0.0, 0.0, -span * 0.55),
        (span * 0.4, 0.0, -span * 0.35),
        (span * 0.8, 0.0, span * 0.15),
    ]
    for i in range(len(pts) - 1):
        w0 = 0.28 + 0.85 * sin(pi * i / (len(pts) - 1))
        w1 = 0.28 + 0.85 * sin(pi * (i + 1) / (len(pts) - 1))
        _taper(parts, outer, pts[i], pts[i + 1], w0 * 1.5, w1 * 1.5)
        _taper(parts, core, pts[i], pts[i + 1], w0 * 0.8, w1 * 0.8)
    return parts


def add_crystal(bones: dict, name: str, core: str = "#ff78f8", shell: str = "#c6f0ff9a",
                base: str = "#2a1f36", scale: float = 1.0, parent: str = "root",
                offset=(0.0, 0.0, 0.0)):
    """End Crystal floating diamond on obsidian pedestal."""
    parts = _bone(bones, name, parent, offset)
    s = scale
    _block(parts, base, 0, -1.2 * s, 0, 4.4 * s, 2.4 * s, 4.4 * s)
    _block(parts, "#5a3276", 0, -2.5 * s, 0, 3.2 * s, 0.7 * s, 3.2 * s)
    _taper(parts, core, (0, -6.4 * s, 0), (0, -10.8 * s, 0), 3.0 * s, 0.1 * s)
    _taper(parts, core, (0, -6.4 * s, 0), (0, -2.8 * s, 0), 3.0 * s, 0.1 * s)
    _block(parts, shell, 0, -6.6 * s, 0, 3.7 * s, 3.7 * s, 3.7 * s)
    return parts


def add_web_mesh(bones: dict, name: str, col: str = "#e8f2f5cc", rim: str = "#b984e8b8",
                 radius: float = 8.5, parent: str = "root", offset=(0.0, 0.0, 0.0)):
    parts = _bone(bones, name, parent, offset)
    for i in range(6):
        a = i * tau / 6.0
        _taper(parts, col, (0, -0.35, 0), (cos(a) * radius, -0.35, sin(a) * radius), 0.32, 0.22)
    for r in (radius * 0.48, radius * 0.88):
        for i in range(6):
            a0, a1 = i * tau / 6.0, (i + 1) * tau / 6.0
            _taper(parts, rim if r > radius * 0.6 else col,
                   (cos(a0) * r, -0.4, sin(a0) * r), (cos(a1) * r, -0.4, sin(a1) * r), 0.26, 0.26)
    return parts


def add_anchor_prop(bones: dict, name: str = "fx_anchor", iron: str = "#38545c",
                    trim: str = "#6de2cf", parent: str = "root", offset=(0.0, 0.0, 0.0)):
    parts = _bone(bones, name, parent, offset)
    _block(parts, iron, 0, 0, -2.0, 1.3, 1.3, 10.5)
    _block(parts, trim, 0, 0, 2.2, 3.8, 1.0, 1.0)
    _taper(parts, iron, (0, 0, -6.2), (-4.4, 0, -3.2), 1.4, 0.3)
    _taper(parts, iron, (0, 0, -6.2), (4.4, 0, -3.2), 1.4, 0.3)
    _taper(parts, trim, (-4.4, 0, -3.2), (-5.2, 0, -1.2), 1.1, 0.08)
    _taper(parts, trim, (4.4, 0, -3.2), (5.2, 0, -1.2), 1.1, 0.08)
    return parts


def add_minion_cube(bones: dict, name: str, body_col: str, eye_col: str, size: float = 4.2,
                    parent: str = "root", offset=(0.0, 0.0, 0.0)):
    parts = _bone(bones, name, parent, offset)
    _block(parts, body_col, 0, -size * 0.5, 0, size, size, size)
    _block(parts, eye_col, -size * 0.24, -size * 0.56, -size * 0.51, size * 0.22, size * 0.22, 0.25)
    _block(parts, eye_col, size * 0.24, -size * 0.56, -size * 0.51, size * 0.22, size * 0.22, 0.25)
    return parts


# ---------------------------------------------------------------------------
# Live skill & action profile lookup
# ---------------------------------------------------------------------------
def load_live_meta(rig_id: str):
    """Return live catalog profession dict and action_profiles dict for rig_id."""
    base = rig_id.removesuffix("_grounded")
    spec = DATA[base]
    prof_path = ASSETS / "action_profiles" / f"{base}.json"
    timings = json.loads(prof_path.read_text("utf8")) if prof_path.exists() else {}
    return base, spec, timings


def core_slot_skill(rig_id: str, slot: int) -> tuple[str, str]:
    """Return (skill_id, display_name) for slot 1..4 matching compose.py & publish.py."""
    base, spec, _ = load_live_meta(rig_id)
    opts = [k for k, v in spec["skills"].items() if v.get("slot") == slot]
    if not opts:
        raise ValueError(f"Missing slot {slot} on {rig_id}")
    sk = opts[-int(base != rig_id)]
    return sk, spec["skills"][sk]["name"]


# ---------------------------------------------------------------------------
# Clip baker & strict seam/loop validator
# ---------------------------------------------------------------------------
def bake_clip_tracks(bones: dict, frames: list[dict], clip_id: str, loop: bool) -> dict:
    active = set().union(*frames) if frames else set()
    unknown = active - set(bones)
    if unknown:
        raise ValueError(f"Unknown bones in {clip_id}: {sorted(unknown)[:8]}")
    tracks = {}
    for bone in bones:
        if bone not in active:
            continue
        series = []
        for pose in frames:
            val = normalize_val(pose.get(bone, (0.0, 0.0, 0.0)))
            q = quat(*val[:3])
            if series and sum(x * y for x, y in zip(q, series[-1][3:7])) < 0.0:
                q = [-x for x in q]
            sample = [round(float(x), 6) for x in (val[3], val[4], val[5], *q, val[6], val[7], val[8])]
            if not all(math.isfinite(x) for x in sample):
                raise ValueError(f"Non-finite sample in {clip_id}/{bone}: {sample}")
            series.append(sample)
        if loop:
            # Verify loop closure (up to quaternion antipode)
            x, y = series[0], series[-1]
            pos_err = max(abs(x[i] - y[i]) for i in (0, 1, 2, 7, 8, 9))
            q_dot = abs(sum(x[i] * y[i] for i in range(3, 7)))
            if pos_err > 1e-4 or q_dot < 0.99999:
                raise ValueError(f"Loop seam mismatch on {clip_id}/{bone}: pos={pos_err:.5f}, qdot={q_dot:.6f}")
            # Snap exact identical final frame for clean looping
            series[-1] = list(series[0])
        tracks[bone] = series
    return tracks


def check_links(clips: list[dict], loops: set[str], links: list[tuple[str, str]],
                ignore_prefixes=("fx_",), ignore_bones=("arrow",)) -> None:
    """Assert every loop closes and every linked clip pair matches at endpoints."""
    by_id = {c["id"]: c for c in clips}
    assert [c["id"] for c in clips[:7]] == ["idle", "move", "attack", "q", "w", "e", "r"], \
        f"First 7 slots must be core slots, got {[c['id'] for c in clips[:7]]}"

    def check_pair(a: str, b: str):
        ta, tb = by_id[a]["tracks"], by_id[b]["tracks"]
        for k in set(ta) | set(tb):
            if k in ignore_bones or any(k.startswith(p) for p in ignore_prefixes):
                continue
            xa = ta[k][-1] if k in ta else REST_TRACK
            xb = tb[k][0] if k in tb else REST_TRACK
            err = max(abs(xa[i] - xb[i]) for i in (0, 1, 2, 7, 8, 9))
            qdot = abs(sum(xa[i] * xb[i] for i in range(3, 7)))
            if err > 1.5e-4 or qdot < 0.99998:
                raise AssertionError(
                    f"Seam mismatch {a}[-1] -> {b}[0] on bone '{k}': err={err:.5f}, qdot={qdot:.6f}"
                )

    for k in loops:
        if k in by_id:
            check_pair(k, k)
    for a, b in links:
        if a in by_id and b in by_id:
            check_pair(a, b)


def parse_marks(marks_str: str, count: int) -> list[dict]:
    points = []
    for pair in marks_str.split("|"):
        sec_s, label = pair.strip().split(" ", 1)
        frame = max(1, min(count + 1, round(float(sec_s) * FPS) + 1))
        points.append({"frame": frame, "label": label})
    return points


def build_studio_payload(
    rig_id: str,
    states: list[tuple],
    loops: set[str],
    sampler,
    equip_fn=None,
    skill_map: dict[str, str] | None = None,
    extra_links: list[tuple[str, str]] | None = None,
    ignore_bones: tuple[str, ...] = ("arrow",),
) -> dict:
    """Build a complete Batch 2 hero raw JSON payload from states + sampler.

    Each entry in `states` is:
      (clip_id, group, display_name, duration_sec, cue, contact_sec, marks_str)
    Slots 0..6 MUST be ('idle', 'move', 'attack', 'q', 'w', 'e', 'r').
    Slots 3..6 automatically pull live skill names & skillIds from catalog/default.json.
    """
    base, spec, timings = load_live_meta(rig_id)
    from dragon_review.source import RIGS, bind, atlas
    bones = bind(rig_id) if rig_id in RIGS else build_base_rig(rig_id)["bones"]
    if equip_fn is not None:
        equip_fn(bones)

    skill_map = skill_map or {}
    clips = []
    slot_skill_ids = {}
    for slot in range(1, 5):
        sk, sk_name = core_slot_skill(rig_id, slot)
        slot_skill_ids[("q", "w", "e", "r")[slot - 1]] = (sk, sk_name)

    for i, (cid, group, name, duration, cue, peak, marks_str) in enumerate(states):
        count = max(4, round(duration * FPS))
        if cid in slot_skill_ids:
            sk, live_name = slot_skill_ids[cid]
            name = live_name
        elif cid in skill_map:
            mapped = skill_map[cid]
            if mapped in slot_skill_ids:
                sk = slot_skill_ids[mapped][0]
            elif mapped in spec["skills"]:
                sk = mapped
            else:
                sk = cid
        elif cid == "passive" or cid.startswith("passive_"):
            sk = spec["passiveId"]
        else:
            sk = cid

        meta = timings.get(sk, {}) if sk in timings else {}
        logic_contact = meta.get("contactMs", 0)
        logic_duration = meta.get("durationMs", 0)
        is_loop = cid in loops

        frames = []
        for f in range(count + 1):
            u = f / count
            sec = f / FPS
            pose = sampler(bones, cid, sec, duration, u)
            frames.append(pose)

        tracks = bake_clip_tracks(bones, frames, f"{rig_id}/{cid}", is_loop)
        marks = parse_marks(marks_str, count)
        contact = -1 if peak < 0 else max(0, min(count, round(peak * FPS)))
        clips.append(dict(
            id=cid,
            name=name,
            group=group,
            cue=cue,
            skillId=sk,
            marks=marks,
            loop=is_loop,
            fps=FPS,
            frames=count + 1,
            contact=contact,
            logicContact=logic_contact,
            logicDuration=logic_duration,
            tracks=tracks,
        ))

    # Build default links: every non-loop, non-death/respawn/chain clip returns to idle.
    custom_sources = {a for a, _ in (extra_links or [])}
    custom_targets = {b for _, b in (extra_links or [])}
    links = list(extra_links or [])
    for c in clips:
        cid = c["id"]
        if cid in loops:
            continue
        if cid == "death":
            if "death" not in custom_targets:
                links.append(("idle", "death"))
            if any(x["id"] == "respawn" for x in clips) and "death" not in custom_sources:
                links.append(("death", "respawn"))
            continue
        if cid == "respawn":
            if "respawn" not in custom_sources:
                links.append(("respawn", "idle"))
            continue
        if cid not in custom_targets:
            links.append(("idle", cid))
        if cid not in custom_sources:
            links.append((cid, "idle"))

    check_links(clips, loops, links, ignore_bones=ignore_bones)
    display_hero = spec["name"] + (" · 栖落" if rig_id.endswith("_grounded") else "")
    data = dict(id=rig_id, name=display_hero, bones=bones, clips=clips)
    if rig_id in RIGS:
        data.update(triangleAtlas=atlas(rig_id),geometrySource='client-costume-v1')
    return data


# ---------------------------------------------------------------------------
# Generic non-humanoid reaction helpers (hurt, stun, death, respawn, recall, taunt)
# Built to work authentically on quadrupeds, flyers, floaters, cubes, and arthropods!
# ---------------------------------------------------------------------------
def envelope_seam(u: float, edge: float = 0.08) -> float:
    """Zero at u=0 and u=1, 1.0 in interior [edge, 1-edge], smooth C1 tangents."""
    return ramp(u, 0.0, edge) * (1.0 - ramp(u, 1.0 - edge, 1.0))


def death_progress(u: float) -> float:
    """0 at u=0 (idle pose), rises smoothly to 1.0 by u=0.72 and settles cleanly to u=1.0."""
    return smoother(clamp(u / 0.72))


def respawn_progress(u: float) -> float:
    """Starts at 1.0 (exact match to death end pose) at u=0, returns to 0.0 (idle) at u=1."""
    return 1.0 - smoother(clamp((u - 0.14) / 0.80))
