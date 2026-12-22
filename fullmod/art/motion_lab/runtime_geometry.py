"""Export the actual review rigs for player rendering. No preview effect volumes.

    py -3.11 -B fullmod/art/motion_lab/runtime_geometry.py --output target/motionlab/geo

The optional --input is a directory of final <style>.json files shared with
runtime_tracks.py. --output is an assets/mobarena directory. Review files
are only build inputs. Mounted models and held equipment are part of the same
hierarchy as their rider, including geometry that crosses an original hinge.
"""
from __future__ import annotations

import argparse
from collections import defaultdict
import gzip
import io
import json
import math
from pathlib import Path
from struct import pack
from unittest.mock import patch

from PIL import Image

import geometry
from combined.pose_to_blend import SOURCE

HEROES = tuple(sorted(h for h in SOURCE if not h.startswith('ender_dragon')))
MOUNTS = {'skeleton_horse_rider': 'skeleton_horse_mount', 'spider_jockey': 'spider_mount'}
assert len(HEROES) == 51


def uv_map(hero):
    """Keep UV provenance through anatomical splits and mount reparenting.

    The exported review file only holds face colours. Rerun the deterministic
    costume adapter, tagging each source cuboid before it is split at elbows,
    knees and wrists. A translated/reparented mesh keeps its own UV mapping.
    Hand-positioned equipment without a matching source uses its face palette.
    """
    source = {}
    for style in (hero, MOUNTS.get(hero)):
        if not style:
            continue
        shape = geometry._library()[style]
        passes = {}
        for layer in shape.get("renderPasses", []):
            for name, indices in layer["boxes"].items():
                for i in indices:
                    passes[name, i] = (layer['blend']=='translucent', layer.get('emissive', False))
        for name, bone in shape['bones'].items():
            for i, row in enumerate(bone['boxes']):
                material = (style, *passes.get((name, i), (False, False)))
                source[id(row)] = (material, (int(row[0]), int(row[1]), *row[5:8]))

    part = geometry._part
    def tagged(row, corners, sample):
        box = part(row, corners, sample)
        box['uv'] = source[id(row)]
        return box

    with patch.object(geometry, '_part', tagged):
        adapted = geometry.build(hero)['bones']
    keyed = {}
    relatives = defaultdict(set)
    for name, bone in adapted.items():
        for box in bone['boxes']:
            if 'uv' in box:
                absolute, relative = keys(name, box)
                keyed[absolute] = box['uv']
                relatives[relative].add(box['uv'])

    def lookup(name, box):
        absolute, relative = keys(name, box)
        result = keyed.get(absolute)
        if result is not None:
            return result
        candidates = relatives.get(relative, ())
        if len(candidates)==1:
            return next(iter(candidates))
        return None
    return lookup


def keys(name, box):
    points = box['v']
    colors = tuple(box['c'])
    absolute = (name, colors, tuple(round(x,5) for v in points for x in v))
    relative = (colors, tuple(round(a-b,5) for v in points for a,b in zip(v,points[0])))
    return absolute, relative


def write_name(buf, name):
    raw = name.encode('ascii')
    buf.write(pack('>B', len(raw)))
    buf.write(raw)


def export(hero, path, output):
    data = json.loads(path.read_text('utf-8-sig'))
    if data['id'] != hero:
        raise ValueError(f'Unexpected rig in {path}')
    bones = data['bones']
    # Keep empty joints for evaluation (including sockets and prop pivots).
    # Exclude review-only field markers, projectiles and dummy targets.
    omitted = set()
    palette = {}
    batches = defaultdict(lambda: defaultdict(list))
    lookup = uv_map(hero)
    for i, (name, bone) in enumerate(bones.items()):
        if name.startswith('fx_') or bone['parent'] in omitted:
            omitted.add(name)
            continue
        for box in bone['boxes']:
            points = [x for v in box['v'] for x in v]
            if len(points)!=24 or not all(math.isfinite(x) for x in points):
                raise ValueError(f'Invalid corners in {hero}/{name}')
            uv = lookup(name,box)
            if uv:
                layer, region = uv
                record = pack('>HH3f', *region)
            else:
                rgba = [bytes.fromhex(c[1:]+('ff' if len(c)==7 else '')) for c in box['c']]
                if not any(pixel[3] for pixel in rgba):
                    continue
                layer = ('', any(pixel[3]!=255 for pixel in rgba), False)
                record = pack('>6H', *(palette.setdefault(c,len(palette)) for c in rgba))
            batches[layer][i].append(pack('>24f', *points) + record)
    if not any(style==hero for style,_,_ in batches):
        raise ValueError(f'No original texture for {hero}')
    if palette:
        # Address each swatch at its texel center. Every face has constant UV.
        image = Image.new('RGBA',(len(palette),1))
        image.putdata([tuple(c) for c in palette])
        png = output/'textures/entity/motion'/f'{hero}.png'
        png.parent.mkdir(parents=True, exist_ok=True)
        image.save(png)

    buf = io.BytesIO()
    buf.write(pack('>4sHB',b'MOG1',len(bones),len(batches)))
    indices = {None:-1}
    for i,(name,bone) in enumerate(bones.items()):
        write_name(buf,name)
        buf.write(pack('>h6f',indices[bone['parent']],*bone['offset'],*bone['rotation']))
        indices[name]=i
    assert next(iter(bones))=='root' and bones['root']['offset']==[0,24,0]
    counts = [0,0]
    for (style,alpha,glow), sections in sorted(batches.items(), key=lambda x:(x[0][1],x[0][2],not x[0][0],x[0][0])):
        shape = geometry._library().get(style)
        width,height = (shape['width'],shape['height']) if style else (len(palette),1)
        write_name(buf,style)
        buf.write(pack('>BHHH',int(alpha)+2*int(glow),width,height,len(sections)))
        for i,records in sections.items():
            counts[int(not style)] += len(records)
            buf.write(pack('>HH',i,len(records)))
            buf.writelines(records)
    payload = gzip.compress(buf.getvalue(),compresslevel=8,mtime=0)
    dest=output/'motion'/f'{hero}.geo'
    dest.parent.mkdir(parents=True,exist_ok=True)
    dest.write_bytes(payload)
    print(f'{hero:<22} {len(bones):3} joints {counts[0]:4} native {counts[1]:4} accessory {len(batches):2} layers {len(payload):6} bytes')
    return len(payload),*counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--input',type=Path)
    parser.add_argument('--output',type=Path,required=True)
    args=parser.parse_args()
    totals=[0,0,0]
    for hero in HEROES:
        src=(args.input or SOURCE[hero]/'final')/f'{hero}.json'
        result=export(hero,src,args.output)
        totals=[x+y for x,y in zip(totals,result)]
    print(f'{len(HEROES)} styles, {totals[0]} bytes, {totals[1]} native and {totals[2]} palette cuboids.')


if __name__=='__main__':
    main()
