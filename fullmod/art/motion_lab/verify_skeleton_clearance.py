"""Detect unintended contacts in the skeleton archer's baked animation tracks.

Requires NumPy and SciPy in the regular Python environment. Run after baking:
    python -B fullmod/art/motion_lab/verify_skeleton_clearance.py --extended --check
    python -B fullmod/art/motion_lab/verify_skeleton_clearance.py --only w,ready --rate 2 --detail

Distances are in model pixels. Frames are one-based as in the viewer. Box indices
are zero-based. Counts refer to distinct samples per clip, including any requested
interpolated frames. This checks the original clips, before custom pose edits.
"""
import argparse
import json
import math
from pathlib import Path

import numpy as np
from scipy.spatial.transform import Rotation, Slerp

DEFAULT_SOURCE = (Path(__file__).resolve().parents[3] /
                  "target/motionlab/skeleton-v2/final/skeleton.json")
REST = [0, 0, 0, 0, 0, 0, 1, 1, 1, 1]
# Same eight-corner ordering as blend.py and the WebGL viewer. The slim bow
# uses tapered rings. Include both diagonals and their normals for nonplanar
# side faces, so the separating-axis test covers the convex hull of each part.
FACES = np.array(((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1),
                  (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)))
EDGES = np.array([(a, a ^ bit) for bit in (1, 2, 4) for a in range(8) if not a & bit])
DIAGONALS = np.vstack((FACES[:, [0, 2]], FACES[:, [1, 3]]))
LIMBS = {"bow_upper", "bow_lower"}
STRINGS = {"bow_string_top", "bow_string_bottom"}
FOREARMS = {"right_forearm", "left_forearm"}
HANDS = {"right_hand", "left_hand"}
PROJECTILES = {"arrow", "bone_blade", "rain_arrow"}
REQUIRED = LIMBS | STRINGS | FOREARMS | HANDS | {"weapon", "head", "body"}
CONTACTS = (
    ("right_hand", "arrow"), ("right_hand", "bow_string_top"),
    ("right_hand", "bow_string_bottom"), ("right_hand", "right_forearm"),
    ("left_hand", "left_forearm"), ("left_hand", "weapon"),
)


def world(bones, clip, rate=1):
    """Return world vertices and axis-aligned broad-phase bounds per bone."""
    frames = np.arange(clip["frames"])
    samples = np.arange((len(frames) - 1) * rate + 1) / rate
    transforms = {None: (np.eye(3), np.zeros(3))}
    for name, bone in bones.items():
        track = np.asarray(clip["tracks"].get(name, [REST]), dtype=float)
        if (track.shape not in ((1, 10), (len(frames), 10)) or
                not np.isfinite(track).all()):
            raise ValueError(f"Invalid animation track {clip['id']}/{name}")
        rotations = Rotation.from_quat(track[:, 3:7])
        if rate > 1 and len(track) > 1:
            rotations = Slerp(frames, rotations)(samples)
            track = np.array([np.interp(samples, frames, values) for values in track.T]).T
        parent, origin = transforms[bone["parent"]]
        bind = Rotation.from_euler("xyz", bone["rotation"], degrees=True).as_matrix()
        basis = (parent @ bind @ rotations.as_matrix()) * track[:, None, 7:]
        position = origin + (parent @ (track[:, :3] + bone["offset"])[:, :, None])[..., 0]
        transforms[name] = basis, position
        if bone.get("triangles"):
            from dragon_review.blender_skin import local_vertices
            vertices = local_vertices(bone)
            xyz = (vertices[None] @ basis.swapaxes(-1,-2) + position[:,None,:])[:, None]
            if len(xyz)==1:
                xyz = np.broadcast_to(xyz, (len(samples), *xyz.shape[1:]))
            yield name, (xyz, xyz.min(axis=2), xyz.max(axis=2))
            continue
        if not bone["boxes"]:
            continue
        corners = np.asarray([box["v"] for box in bone["boxes"]], dtype=float)
        if corners.shape[1:] != (8, 3) or not np.isfinite(corners).all():
            raise ValueError(f"Invalid geometry on {name}")
        xyz = corners[None] @ basis[:, None].swapaxes(-1, -2) + position[:, None, None, :]
        if len(xyz) == 1:
            xyz = np.broadcast_to(xyz, (len(samples), *xyz.shape[1:]))
        yield name, (xyz, xyz.min(axis=2), xyz.max(axis=2))


def axes(vertices):
    """Find face normals and possible hull edges, including warped bow parts."""
    a, b, c, d = (vertices[:, column] for column in FACES.T)
    normal = np.cross(b - a, d - a)
    edges = vertices[:, EDGES[:, 1]] - vertices[:, EDGES[:, 0]]
    if np.any(np.abs(np.sum(normal * (c - a), axis=-1)) > 1e-7):
        normal = np.concatenate((normal, np.cross(b - a, c - a),
                                 np.cross(c - a, d - a), np.cross(c - b, d - b)), axis=1)
        edges = np.concatenate((edges, vertices[:, DIAGONALS[:, 1]] -
                                vertices[:, DIAGONALS[:, 0]]), axis=1)
    return normal, edges


def sat(a, b):
    """Minimum separation distance for overlapping convex components."""
    normals_a, edges_a = axes(a)
    normals_b, edges_b = axes(b)
    skew = np.cross(edges_a[:, :, None], edges_b[:, None]).reshape(len(a), -1, 3)
    directions = np.concatenate((normals_a, normals_b, skew), axis=1)
    lengths = np.linalg.norm(directions, axis=-1)
    pa = a @ directions.swapaxes(-1, -2)
    pb = b @ directions.swapaxes(-1, -2)
    depth = np.minimum(pa.max(1) - pb.min(1), pb.max(1) - pa.min(1))
    # Parallel edges produce zero cross products and cannot separate a pair.
    depth = np.divide(depth, lengths, out=np.full_like(depth, np.inf), where=lengths > 1e-8)
    return depth.min(1)


def collision(first, second, eps=1e-4):
    """Yield (depth, sample index, first box index, second box index)."""
    a, lower_a, upper_a = first
    b, lower_b, upper_b = second
    possible = (np.all(upper_a[:, :, None] > lower_b[:, None] + eps, axis=-1) &
                np.all(upper_b[:, None] > lower_a[:, :, None] + eps, axis=-1))
    frames, ai, bi = possible.nonzero()
    # Keep intermediate projections bounded even for a long hold on a joint.
    for start in range(0, len(frames), 512):
        part = slice(start, start + 512)
        depths = sat(a[frames[part], ai[part]], b[frames[part], bi[part]])
        for index in np.flatnonzero(depths > eps):
            offset = start + index
            yield depths[index], frames[offset], ai[offset], bi[offset]


def pairs(names, extended):
    """Canonical order prevents double counting the same hand/limb pair."""
    torso = set(names) - PROJECTILES - LIMBS - STRINGS - HANDS - FOREARMS - {"weapon"}
    groups = [
        ("right_hand", torso | LIMBS | {"left_hand", "left_forearm", "weapon"}),
        ("bow_lower", torso | FOREARMS),
        ("bow_upper", torso | FOREARMS),
    ]
    if extended:
        # The right elbow and its shoulder pad share a seam with the forearm.
        # The left palm, grip, and left wrist intentionally share an anchor.
        groups += [
            ("bow_string_bottom", torso | FOREARMS | {"left_hand"}),
            ("bow_string_top", torso | FOREARMS | {"left_hand"}),
            ("weapon", torso | FOREARMS),
            ("arrow", torso | FOREARMS | LIMBS | {"weapon", "left_hand"}),
            ("left_hand", torso),
            ("right_forearm", (torso - {"right_arm", "right_pauldron"}) |
             {"left_forearm", "left_hand"}),
        ]
    for source, targets in groups:
        for target in sorted(targets):
            yield source, target


def frame_ranges(frames, rate):
    """Combine consecutive affected samples into compact viewer frame spans."""
    ranges = []
    for frame in sorted(frames):
        if not ranges or ranges[-1][1] + 1 != frame:
            ranges.append([frame, frame])
        else:
            ranges[-1][1] = frame
    return ",".join(f"{1 + a / rate:g}-{1 + b / rate:g}" if a != b
                    else f"{1 + a / rate:g}" for a, b in ranges)


def inspect_clip(bones, clip, args):
    geometry = dict(world(bones, clip, args.rate))
    missing = REQUIRED - geometry.keys()
    if missing:
        raise ValueError(f"Missing skeleton geometry {sorted(missing)}")
    counts = {}
    lines = []
    checks = list(pairs(geometry, args.extended))
    if args.contacts:
        checks += list(CONTACTS)
    for source, target in checks:
        if target not in geometry:
            continue
        expected = (source, target) in CONTACTS
        hits = list(collision(geometry[source], geometry[target], args.eps))
        if "arrow" in (source, target):
            # Scaled-down hidden arrows are not visible contact points.
            vertices = geometry["arrow"][0]
            hits = [h for h in hits if np.linalg.norm(
                np.ptp(vertices[h[1]].reshape(-1, 3), axis=0)) > 10]
        if not hits:
            continue
        frames = {h[1] for h in hits}
        if not expected:
            counts.setdefault(source, set()).update(frames)
        depth, sample, i, j = max(hits)
        prefix = "contact " if expected else ""
        line = (f"{prefix}{source}/{target} x{len(frames)} "
                f"max={depth:.4f}@{1 + sample / args.rate:g} [{i},{j}]")
        if args.detail:
            line += " " + frame_ranges(frames, args.rate)
        if not args.brief or expected:
            lines.append(line)
    summary = ",".join(f"{name}:{len(frames)}" for name, frames in counts.items())
    print(clip["id"], summary or "clear", flush=True)
    for line in lines:
        print("  " + line)
    return counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("src", nargs="?", type=Path, default=DEFAULT_SOURCE)
    parser.add_argument("--only", help="Comma-separated clip IDs, e.g. ready,w,attack2,rapid")
    parser.add_argument("--eps", type=float, default=1e-4, help="Ignore penetration up to this many model pixels")
    parser.add_argument("--rate", type=int, default=1, help="Samples per frame interval, including the original poses")
    parser.add_argument("--detail", action="store_true", help="Print all affected frame ranges")
    parser.add_argument("--extended", action="store_true", help="Include bow strings, riser, left hand and right forearm")
    parser.add_argument("--contacts", action="store_true", help="Also report permitted contacts separately")
    parser.add_argument("--brief", action="store_true", help="Show only clip totals for unexpected contacts")
    parser.add_argument("--check", action="store_true", help="Exit 1 on any unexpected penetration")
    args = parser.parse_args()
    if args.rate < 1 or not math.isfinite(args.eps) or args.eps < 0:
        parser.error("--rate must be positive and --eps must be finite and nonnegative")
    try:
        data = json.loads(args.src.read_text("utf-8"))
        clips = {c["id"]: c for c in data["clips"]}
        selected = [name.strip() for name in args.only.split(",")] if args.only is not None else list(clips)
        unknown = set(selected) - clips.keys()
        if unknown or not selected:
            parser.error(f"No matching clip for {sorted(unknown)}")
        failed = 0
        for name in dict.fromkeys(selected):
            failed += bool(inspect_clip(data["bones"], clips[name], args))
    except (OSError, ValueError, KeyError) as error:
        parser.error(str(error))
    return int(args.check and failed > 0)


if __name__ == "__main__":
    raise SystemExit(main())
