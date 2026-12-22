"""Blender skin for the project's triangle costume with shared seam weights.

The client stores one run of triangle records per bone. Weld equal positions
only within that run. Coincident vertices shared by multiple bones keep their
original positions and UVs but follow the same blend of those bones.
"""
from __future__ import annotations

import base64
from pathlib import Path
from tempfile import TemporaryDirectory
import numpy as np

_RECORD = np.dtype([('v', '>f4', (3, 5)), ('emission', 'u1')])
_HEADER = 'data:image/png;base64,'


def _triangles(bone):
    encoded = bone.get('triangles')
    raw = base64.b64decode(encoded, validate=True) if encoded else b''
    faces = np.frombuffer(raw, dtype=_RECORD)
    if not np.isfinite(faces['v']).all() or (faces['emission'] > 1).any():
        raise ValueError('Invalid triangle costume data')
    return faces


def _geometry(bone):
    records = _triangles(bone)
    corners = records['v'].reshape(-1, 5)
    xyz, indices = np.unique(corners[:, :3], axis=0, return_inverse=True)
    tris = indices.reshape(-1, 3)
    boxes = np.array([b['v'] for b in bone['boxes']], dtype=np.float64).reshape(-1, 3)
    return np.vstack((xyz, boxes)), tris, corners[:, 3:], records['emission']


def local_vertices(bone):
    """Bone-local game pixels in mesh index order, without requiring bpy."""
    return _geometry(bone)[0]


def verify_skin(data, mesh):
    """Verify skin topology and material data after reopening the blend."""
    from blend import FACES, rgba

    bones = data['bones']
    by_key = {key: local_vertices(b) for key, b in bones.items()}
    assert len(mesh.vertices) == sum(map(len, by_key.values()))
    assert mesh.uv_layers.active.name == 'Atlas'
    assert mesh.color_attributes.active_color.name == 'Costume'
    atlas = mesh.materials[0].node_tree.nodes.active.image
    assert atlas.packed_file.data == base64.b64decode(data['triangleAtlas'][len(_HEADER):], validate=True)
    for index, mat in enumerate(mesh.materials):
        shader = mat.node_tree.nodes['Principled BSDF']
        tex = mat.node_tree.nodes.active
        assert tex.image.packed_file and (index == 2 or tex.image == atlas)
        assert shader.inputs['Base Color'].links[0].from_node == tex
        assert shader.inputs['Emission Color'].is_linked == (index > 0)

    def read(collection, field, columns, dtype):
        out = np.empty((len(collection), columns), dtype=dtype)
        collection.foreach_get(field, out.ravel())
        return out

    counts = read(mesh.polygons, 'loop_total', 1, np.int32).ravel()
    slots = read(mesh.polygons, 'material_index', 1, np.int32).ravel()
    indices = read(mesh.loops, 'vertex_index', 1, np.int32).ravel()
    uv = read(mesh.uv_layers.active.data, 'uv', 2, np.float32)
    colors = read(mesh.color_attributes.active_color.data, 'color', 4, np.float32)
    surface = np.repeat(slots < 2, counts)
    assert np.allclose(colors[surface], _linear_samples(atlas, uv[surface]), atol=1e-6)
    if not surface.all():
        strip = mesh.materials[2].node_tree.nodes.active.image
        palette = np.array(strip.pixels[:]).reshape(-1, 4)
        sampled = palette[(uv[~surface, 0] * len(palette)).astype(int)]
        assert np.allclose(colors[~surface], sampled, atol=1e-6)

    face = corner = start = 0
    for name, bone in bones.items():
        xyz = by_key[name]
        records = _triangles(bone)
        n = len(records)
        if n:
            cs = slice(corner, corner + n * 3)
            assert np.all(counts[face:face+n] == 3)
            assert np.array_equal(slots[face:face+n], records['emission'])
            corners = records['v'].reshape(-1, 5)
            assert np.all(indices[cs] >= start)
            assert np.array_equal(xyz[indices[cs] - start], corners[:, :3])
            assert np.array_equal(uv[cs, 0], corners[:, 3])
            assert np.array_equal(uv[cs, 1], 1 - corners[:, 4])
            face += n
            corner += n * 3
        start += len(xyz) - 8 * len(bone['boxes'])
        for box in bone['boxes']:
            assert np.all(counts[face:face+6] == 4) and np.all(slots[face:face+6] == 2)
            assert np.array_equal(indices[corner:corner+24], FACES.ravel() + start)
            expected = np.repeat([rgba(c) for c in box['c']], 4, axis=0)
            assert np.allclose(colors[corner:corner+24], expected, atol=1e-6)
            start += 8
            face += 6
            corner += 24
    assert face == len(mesh.polygons) and corner == len(mesh.loops)
    return by_key


def _atlas(data):
    import bpy

    encoded = data['triangleAtlas']
    if not encoded.startswith(_HEADER):
        raise ValueError('Expected the PNG costume atlas')
    raw = base64.b64decode(encoded[len(_HEADER):], validate=True)
    name = data['id'] + '.png'
    with TemporaryDirectory(prefix='mobarena-rig-') as temp:
        path = Path(temp) / name
        path.write_bytes(raw)
        image = bpy.data.images.load(str(path), check_existing=False)
        image.colorspace_settings.name = 'sRGB'
        image.pack()
        image.filepath_raw = '//' + name
        image.packed_files[0].filepath = image.filepath_raw
    if not image.packed_file or image.packed_file.size != len(raw):
        raise ValueError('Costume atlas was not embedded')
    return image


def _material(mesh, name, atlas, glow=0.0):
    import bpy

    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    tree = mat.node_tree
    shader = tree.nodes.get('Principled BSDF')
    tex = tree.nodes.new('ShaderNodeTexImage')
    tex.image = atlas
    tex.location = (-520, 240)
    tex.interpolation = 'Closest'
    tex.extension = 'EXTEND'
    tree.nodes.active = tex
    tree.links.new(tex.outputs['Color'], shader.inputs['Base Color'])
    tree.links.new(tex.outputs['Alpha'], shader.inputs['Alpha'])
    shader.inputs['Roughness'].default_value = .63
    shader.inputs['Specular IOR Level'].default_value = .22
    if glow:
        tree.links.new(tex.outputs['Color'], shader.inputs['Emission Color'])
        shader.inputs['Emission Strength'].default_value = glow
    mesh.materials.append(mat)


def _linear_samples(atlas, coords):
    width, height = atlas.size
    pixels = np.empty((height, width, 4), dtype=np.float32)
    atlas.pixels.foreach_get(pixels.ravel())
    ix = np.clip((coords[:, 0] * width).astype(int), 0, width - 1)
    iy = np.clip((coords[:, 1] * height).astype(int), 0, height - 1)
    samples = pixels[iy, ix]
    # Blender reads the packed PNG as sRGB bytes, while FLOAT_COLOR is linear.
    rgb = samples[:, :3]
    rgb[:] = np.where(rgb <= .04045, rgb / 12.92, ((rgb + .055) / 1.055) ** 2.4)
    return samples


def skin(data, actor, rest):
    import bpy
    from blend import SCALE, FACES, rgba
    from dragon_review.seams import weights

    atlas = _atlas(data)
    vertices, faces, uv, slots, colors, groups = [], [], [], [], [], {}
    surface = []
    codes = dict.fromkeys(c for b in data['bones'].values() for box in b['boxes'] for c in box['c'])
    palette = {c: (i + .5) / len(codes) for i, c in enumerate(codes)}
    for name, bone in data['bones'].items():
        xyz, triangles, game_uv, emissive = _geometry(bone)
        if not len(xyz):
            continue
        start = len(vertices)
        matrix = np.asarray(rest[name], dtype=np.float64)
        vertices.extend((xyz @ matrix[:3, :3].T / SCALE + matrix[:3, 3]).tolist())
        groups[name] = list(range(start, len(vertices)))
        if len(triangles):
            faces.extend((triangles + start).tolist())
            slots.extend(emissive.tolist())
            # Game UVs grow downwards from the top-left, Blender upwards.
            coords = game_uv.astype(np.float32)
            coords[:, 1] = 1.0 - coords[:, 1]
            surface.extend(range(len(uv), len(uv) + len(coords)))
            uv.extend(coords.tolist())
            colors.extend([(0., 0., 0., 0.)] * len(coords))
        boxes = bone['boxes']
        box_start = len(vertices) - 8 * len(boxes)
        for i, box in enumerate(boxes):
            faces.extend((FACES + box_start + 8 * i).tolist())
            slots.extend([2] * 6)
            for c in box['c']:
                uv.extend([(palette[c], .5)] * 4)
                colors.extend([rgba(c)] * 4)

    mesh = bpy.data.meshes.new(data['id'] + '.mesh')
    mesh.from_pydata(vertices, [], faces)
    mesh.update()
    if len(mesh.loops) != len(uv) or len(mesh.polygons) != len(slots):
        raise ValueError('Triangle/UV topology changed during Blender import')
    layer = mesh.uv_layers.new(name='Atlas')
    uv = np.asarray(uv, dtype=np.float32)
    layer.data.foreach_set('uv', uv.ravel())
    color = mesh.color_attributes.new(name='Costume', type='FLOAT_COLOR', domain='CORNER')
    colors = np.asarray(colors, dtype=np.float32)
    colors[surface] = _linear_samples(atlas, uv[surface])
    color.data.foreach_set('color', colors.ravel())
    mesh.color_attributes.active_color = color

    _material(mesh, 'Costume  ·  Surface', atlas)
    _material(mesh, 'Costume  ·  Emissive', atlas, 1.0)
    if palette:
        # A one-pixel strip keeps FX colours in Solid/Texture viewport mode.
        strip = bpy.data.images.new('FX swatches', width=len(palette), height=1, alpha=True,
                                    float_buffer=True)
        strip.alpha_mode = 'CHANNEL_PACKED'
        strip.pixels.foreach_set(np.asarray([rgba(c) for c in palette], dtype=np.float32).ravel())
        strip.update()
        strip.pack()
        _material(mesh, 'FX  ·  Colour', strip, .35)
    mesh.polygons.foreach_set('material_index', np.asarray(slots, dtype=np.int32))
    mesh.update()

    obj = bpy.data.objects.new(data['name'] + '  ·  Costume', mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.parent = actor
    seam_weights = weights(data['bones'])
    batches = {}
    for name, indices in groups.items():
        obj.vertex_groups.new(name=name)
        for index in indices:
            if index in seam_weights:
                for key, weight in seam_weights[index].items():
                    batches.setdefault((key, weight), []).append(index)
            else:
                batches.setdefault((name, 1.), []).append(index)
    for (key, weight), indices in batches.items():
        obj.vertex_groups[key].add(indices, weight, 'REPLACE')
    mod = obj.modifiers.new('Pose  ·  Seam weights', 'ARMATURE')
    mod.object = actor
    mod.use_bone_envelopes = False
    return obj
