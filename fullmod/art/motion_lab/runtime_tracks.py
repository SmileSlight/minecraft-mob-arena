"""Bake final motion_lab rigs into per-hero MTN1 resources (Python 3.11 + NumPy).

Run with no arguments after the two batch builds, or pass --input DIR with
the 53 final/*.json files from the bake. Geometry is handled separately.
"""
from __future__ import annotations

import argparse
import gzip
import json
import struct
from pathlib import Path

import numpy as np

from combined.pose_to_blend import SOURCE

OUTPUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/mobarena/motion"
REST = np.array([0, 0, 0, 0, 0, 0, 1, 1, 1, 1])
UNITS = np.array([512]*3 + [8192]*4 + [4096]*3)
# Max component offsets in pixels, quaternion component norm, and axis scale.
LIMIT = np.array([.006, .00065, .00055])


def string(value):
    raw = value.encode("ascii")
    if not 0 < len(raw) <= 255:
        raise ValueError(value)
    return struct.pack(">B", len(raw)) + raw


def selected_keys(samples, contact):
    """Subdivide inaccurate spans. Retain exact endpoints and impact poses.

    Keep quantized keys within the error budget at *every* original frame,
    including subparts that pop into existence during an attack. Interpolation
    matches the client (short-arc normalized linear quaternion interpolation).
    """
    samples = np.array(samples, dtype=np.float64)
    q = samples[:, :, 3:7]
    norm = np.linalg.norm(q, axis=2, keepdims=True)
    if (not np.isfinite(samples).all() or (norm < .95).any() or (norm > 1.05).any()
            or np.max(np.abs(samples)) > 100000):
        raise ValueError("invalid transform")
    q /= norm
    # Unwrap antipodal representations. In particular, some loops make a
    # full turn before copying a numerically identical first frame at the end.
    flipped = (q[:, 1:] * q[:, :-1]).sum(axis=2) < 0
    q[:, 1:] *= np.cumprod(np.where(flipped, -1, 1), axis=1)[:, :, None]
    codes = np.rint(samples * UNITS).astype(np.int32)
    decoded = codes / UNITS
    dq = decoded[:, :, 3:7]
    dq /= np.linalg.norm(dq, axis=2, keepdims=True)
    frames = np.arange(codes.shape[1])
    keep = np.zeros(codes.shape[:2], dtype=bool)
    keep[:, [0, -1, contact]] = True
    worst = np.zeros(3)
    # Add one worst key per disjoint span at a time, in parallel on all
    # the bones of a clip. No approximation is carried from clip to clip.
    while True:
        left = np.maximum.accumulate(np.where(keep, frames, 0), axis=1)
        right = np.minimum.accumulate(np.where(keep, frames, len(frames))[:, ::-1], axis=1)[:, ::-1]
        row, at = np.where(~keep)
        if not len(row):
            break
        a, b = left[row, at], right[row, at]
        start, end = decoded[row, a], decoded[row, b]
        end[(start[:, 3:7]*end[:, 3:7]).sum(axis=1) < 0, 3:7] *= -1
        pose = start + (end-start)*((at-a)/(b-a))[:, None]
        pose[:, 3:7] /= np.linalg.norm(pose[:, 3:7], axis=1, keepdims=True)
        err = np.abs(pose-samples[row, at])
        errors = np.stack((err[:, :3].max(axis=1), np.linalg.norm(err[:, 3:7], axis=1),
                           err[:, 7:].max(axis=1)), axis=1)
        excess = (errors/LIMIT).max(axis=1)
        if not np.any(excess > 1):
            worst = errors.max(axis=0)
            break
        # Consecutive missing keys have the same left endpoint within each span.
        groups = np.flatnonzero(np.r_[True, (a[1:] != a[:-1]) | (row[1:] != row[:-1])])
        peak = np.maximum.reduceat(excess, groups)
        add = (excess > 1) & (excess == np.repeat(peak, np.diff(np.r_[groups, len(at)])))
        keep[row[add], at[add]] = True
    # Include the rounding error on the kept keys themselves in the report.
    err = np.abs(samples[keep] - decoded[keep])
    worst = np.maximum(worst, [err[:, :3].max(), np.linalg.norm(err[:, 3:7], axis=1).max(), err[:, 7:].max()])
    if np.any(worst > LIMIT):
        raise ValueError(f"error budget exceeded {worst}")
    return codes - REST*UNITS, keep, worst


def write_track(buf, values, frames):
    # Omit unchanged components, then delta-code each remaining channel.
    channels = np.flatnonzero(values.any(axis=0))
    if not channels.size:
        buf.extend(b'\0\0')
        return
    if np.all(values == values[0]):
        values, frames = values[:1], frames[:1]
    mask = sum(1 << int(i) for i in channels)
    buf.extend(struct.pack(">HH", mask, len(frames)))
    if len(frames) > 1:
        buf.extend(frames.astype(">u2").tobytes())
    selected = values[:, channels]
    selected[1:] -= selected[:-1]
    deltas = (selected << 1) ^ (selected >> 31)
    for n in deltas.T.ravel().tolist():
        while n >= 128:
            buf.append((n & 127) | 128)
            n >>= 7
        buf.append(n)


def encode(actor):
    bones = list(actor["bones"])
    clips = actor["clips"]
    buf = bytearray(b"MTN1" + string(actor["id"]))
    buf.extend(struct.pack(">HH", len(bones), len(clips)))
    for i, (name, bone) in enumerate(actor["bones"].items()):
        parent = bones.index(bone["parent"]) if bone["parent"] is not None else -1
        if parent >= i or (parent == -1) != (name == "root"):
            raise ValueError(f"invalid bone parent {name}")
        buf.extend(string(name))
        buf.extend(struct.pack(">h6f", parent, *bone["offset"], *bone["rotation"]))
    worst = np.zeros(3)
    for clip in clips:
        buf.extend(string(clip["id"]))
        buf.extend(string(clip["skillId"]))
        n, contact = clip["frames"], clip["contact"]
        buf.extend(struct.pack(">HBh?", n, clip["fps"], contact, clip["loop"]))
        tracks = clip["tracks"]
        indices = [bones.index(k) for k in tracks]
        buf.extend(struct.pack(">H", len(indices)))
        if not indices:
            continue
        samples = [t*n if len(t) == 1 else t for t in tracks.values()]
        codes, keep, error = selected_keys(samples, contact)
        worst = np.maximum(worst, error)
        for i, track, keys in zip(indices, codes, keep):
            buf.extend(struct.pack(">H", i))
            write_track(buf, track[keys], np.flatnonzero(keys))
    return gzip.compress(buf, compresslevel=8, mtime=0), worst


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, help="Directory of baked JSONs or its parent")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    parser.add_argument("styles", nargs="*", help="Optional subset of rig IDs to rebuild")
    args = parser.parse_args()
    source = args.input
    if source is not None and (source / "final").is_dir():
        source /= "final"
    args.output.mkdir(parents=True, exist_ok=True)
    count = frames = size = 0
    worst = np.zeros(3)
    for style in args.styles or SOURCE:
        path = (source or SOURCE[style] / "final") / (style + ".json")
        actor = json.loads(path.read_bytes())
        if actor["id"] != style or style not in SOURCE:
            raise ValueError(style)
        payload, error = encode(actor)
        worst = np.maximum(worst, error)
        clips = actor["clips"]
        count += len(clips)
        frames += sum(c["frames"] for c in clips)
        size += len(payload)
        (args.output / (style+".mtn")).write_bytes(payload)
        print(f"{style} {len(clips)} clips {len(payload):,} bytes", flush=True)
    print(f"Total {count:,} clips, {frames:,} frames, {size:,} bytes. Max errors {worst}")
    if not args.styles and (count, frames) != (1269, 82409):
        raise ValueError("unexpected clip or frame count")


if __name__ == "__main__":
    main()
