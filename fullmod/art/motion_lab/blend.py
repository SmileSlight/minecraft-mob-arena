"""Bake a motion review into editable Blender armatures, actions and playback tracks.

Run with bpy 4.5 LTS: python -B fullmod/art/motion_lab/blend.py creeper [other ...]
One Blender unit is one block. Positions and rotation axes in JSON are specified
in CONTRACT.md. The bind and pose transforms stay in that space; the armature
object (and its mesh child) applies the conversion to Blender's Z-up space.
"""
from pathlib import Path
from math import radians, pi
from functools import lru_cache
import json
import sys

import bpy
import numpy as np
from mathutils import Euler, Matrix, Vector

OUT = Path(__file__).resolve().parents[3] / "target/motionlab"
SCALE = 16.
FACES = np.array(((0,1,3,2), (4,6,7,5), (0,4,5,1), (2,3,7,6), (0,2,6,4), (1,5,7,3)))
FLOATERS = {'wither','bee','phantom','ender_dragon','vex','blaze','breeze','ghast',
            'guardian','elder_guardian','zombie_nautilus'}
LINEAR = bpy.types.Keyframe.bl_rna.properties['interpolation'].enum_items['LINEAR'].value
DEFAULT = np.array((0.,0.,0., 1.,0.,0.,0., 1.,1.,1.))  # Blender uses WXYZ
CHANNELS = (('location', 0, 3), ('rotation_quaternion', 3, 7), ('scale', 7, 10))


def fresh_scene():
    # Start with a usable Layout workspace even when executed by the bpy wheel.
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.context.preferences.filepaths.save_version = 0
    scene = bpy.context.scene
    scene.render.resolution_x = 1600
    scene.render.resolution_y = 1000
    scene.render.resolution_percentage = 100
    scene.sync_mode = 'FRAME_DROP'
    world = scene.world = bpy.data.worlds.new('Studio • Dusk')
    world.use_nodes = True
    world.node_tree.nodes['Background'].inputs[0].default_value = (.055, .084, .14, 1.)
    return scene


def bind(data):
    rig = bpy.data.armatures.new(data['id'] + '.skeleton')
    actor = bpy.data.objects.new(data['name'] + '  ·  Rig', rig)
    bpy.context.scene.collection.objects.link(actor)
    actor.rotation_euler = (-pi/2, 0, 0)
    actor.show_in_front = True
    rig.display_type = 'STICK'
    bpy.context.view_layer.objects.active = actor
    actor.select_set(True)
    bpy.ops.object.mode_set(mode='EDIT')
    rotations = {}
    rest = {}
    for key, bone in data['bones'].items():
        local = Euler(tuple(map(radians, bone['rotation'])), 'XYZ').to_matrix()
        rotations[key] = np.array(local, dtype=np.float64)
        m = local.to_4x4()
        m.translation = Vector(bone['offset']) / SCALE
        if bone['parent']:
            m = rest[bone['parent']] @ m
        else:
            m.translation -= Vector((0,24/SCALE,0))
        rest[key] = m
        eb = rig.edit_bones.new(key)
        if key != eb.name:
            raise ValueError("Bone name truncated: " + key)
        if bone['parent']:
            eb.parent = rig.edit_bones[bone['parent']]
        eb.tail.y = .16
        if eb.parent:
            child = Vector(bone['offset']) / SCALE
            if child.y > .05 and max(abs(child.x),abs(child.z)) < .055:
                eb.parent.length = child.y
        eb.matrix = m
    bpy.ops.object.mode_set(mode='OBJECT')
    drivers = rig.collections.new('01  ·  Motion')
    props = rig.collections.new('02  ·  Details')
    animated = set().union(*(clip['tracks'] for clip in data['clips']))
    for key in rest:
        bone = rig.bones[key]
        if np.max(abs(np.array(bone.matrix_local) - np.array(rest[key]))) > 1e-4:
            raise ValueError("Invalid bind matrix: " + key)
        (drivers if key in animated else props).assign(bone)
        bone.color.palette = 'THEME04' if key in animated else 'THEME09'
        actor.pose.bones[key].rotation_mode = 'QUATERNION'
    props.is_visible = False
    return actor, rest, rotations


@lru_cache(maxsize=65536)
def rgba(code):
    srgb = bytes.fromhex(code[1:])
    def linear(c):
        return c / 3294.6 if c <= 10 else ((c/255+.055)/1.055)**2.4
    return tuple(linear(c) for c in srgb[:3]) + ((srgb[3]/255) if len(srgb)>3 else 1.,)


def skin(data, actor, rest):
    if data.get('triangleAtlas'):
        from dragon_review import blender_skin
        return blender_skin.skin(data, actor, rest)
    # Shared corners within a box prevent cracks. Per-corner colour attributes
    # preserve the six different face colours at each shared edge.
    vertices, faces, colors, groups = [], [], [], {}
    for key, bone in data['bones'].items():
        boxes = bone['boxes']
        if not boxes:
            continue
        start = len(vertices)
        mat = np.asarray(rest[key])
        raw = np.array([box['v'] for box in boxes], dtype=np.float64)
        xyz = raw @ mat[:3,:3].T / SCALE + mat[:3,3]
        vertices.extend(xyz.reshape(-1,3).tolist())
        groups[key] = list(range(start,len(vertices)))
        keep = np.arange(len(boxes))[:,None,None]*8 + FACES[None] + start
        colors.extend(rgba(code) for box in boxes for code in box['c'])
        faces.extend(keep.reshape(-1,4).tolist())
    mesh = bpy.data.meshes.new(data['id'] + '.mesh')
    mesh.from_pydata(vertices, [], faces)
    mesh.update()
    color_layer = mesh.color_attributes.new(name='Costume',type='FLOAT_COLOR',domain='CORNER')
    color_layer.data.foreach_set('color', np.repeat(np.asarray(colors,dtype=np.float32),4,axis=0).ravel())
    mesh.color_attributes.active_color = color_layer
    mat = bpy.data.materials.new('Costume  ·  Surface')
    mat.use_nodes = True
    shader = mat.node_tree.nodes.get('Principled BSDF')
    color = mat.node_tree.nodes.new('ShaderNodeVertexColor')
    color.layer_name = color_layer.name
    color.location = (-620, 220)
    mat.node_tree.links.new(color.outputs[0],shader.inputs['Base Color'])
    mat.node_tree.links.new(color.outputs[1],shader.inputs['Alpha'])
    shader.inputs['Roughness'].default_value=.65
    shader.inputs['Specular IOR Level'].default_value=.24
    mesh.materials.append(mat)
    obj = bpy.data.objects.new(data['name']+'  ·  Costume',mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.parent = actor
    for key, indices in groups.items():
        obj.vertex_groups.new(name=key).add(indices, 1., 'REPLACE')
    mod = obj.modifiers.new('Pose  ·  Rigid weights','ARMATURE')
    mod.object = actor
    mod.use_bone_envelopes = False
    return obj


def key_channel(curve, values):
    n = len(values)
    points = np.empty((n,2),dtype=np.float32)
    points[:,0] = np.arange(1,n+1)
    points[:,1] = values
    if np.max(values)-np.min(values)<1e-8:
        points = points[[0,-1]]
    count = len(points)
    keys = curve.keyframe_points
    keys.add(count)
    keys.foreach_set('co',points.ravel())
    keys.foreach_set('interpolation',np.full(count,LINEAR,dtype=np.int32))
    curve.update()


def curves(clip, actor, action, rotation, keys):
    n = clip['frames']
    values = {}
    for key in keys:
        if key not in clip['tracks']:
            samples = np.tile(DEFAULT,(n,1))
        else:
            raw = np.asarray(clip['tracks'][key],dtype=np.float64)
            assert raw.shape == (n,10) and np.isfinite(raw).all(), (actor.name,key,clip['id'])
            samples = raw[:,[0,1,2,6,3,4,5,7,8,9]]
            # NLA offsets are pose-bone local; the game stores parent-axis offsets.
            samples[:,:3] = raw[:,:3] @ rotation[key] / SCALE
            q = samples[:,3:7]
            q /= np.linalg.norm(q,axis=1,keepdims=True)
            switches = np.sum(q[1:]*q[:-1], axis=1) < 0
            q[1:] *= np.cumprod(np.where(switches,-1.,1.))[:,None]
        values[key] = samples
        for path, start, stop in CHANNELS:
            channel_path = actor.pose.bones[key].path_from_id(path)
            for i in range(start,stop):
                curve = action.fcurves.new(data_path=channel_path, index=i-start, action_group=key)
                key_channel(curve, samples[:,i])
    action.slots[0].target_id_type='OBJECT'
    return values


def readback(action, clip, values, rotation):
    n = clip['frames']
    baked = {name:np.tile(DEFAULT,(n,1)) for name in values}
    for curve in action.fcurves:
        key = curve.group.name
        field = curve.data_path.rsplit('.',1)[-1]
        k = curve.array_index + {'location':0,'rotation_quaternion':3,'scale':7}[field]
        count = len(curve.keyframe_points)
        pts = np.empty(count*2,dtype=np.float32)
        curve.keyframe_points.foreach_get('co',pts)
        baked[key][:,k] = pts[1] if count==2 else pts[1::2]
    for key, seq in baked.items():
        if not np.allclose(values[key],seq,rtol=1e-5,atol=1e-6):
            raise ValueError(f"{clip['id']}/{key} F-curve round-trip failed")
        if key in clip['tracks']:
            seq[:,:3] = seq[:,:3] @ rotation[key].T * SCALE
            seq[:,3:7] /= np.linalg.norm(seq[:,3:7],axis=1,keepdims=True)
            result = seq[:,[0,1,2,4,5,6,3,7,8,9]]
            clip['tracks'][key] = np.round(result,6).tolist()


def animate(data, actor, rotation, scene):
    scene.render.fps = data['clips'][0]['fps']
    active = sorted(set().union(*(clip['tracks'] for clip in data['clips'])))
    track = actor.animation_data_create().nla_tracks.new()
    track.name = f"动作预览  ·  01 – {len(data['clips']):02}"
    start = 1
    for index, clip in enumerate(data['clips'],1):
        assert clip['fps'] == scene.render.fps
        name = f"{index:02}  {clip['id'].upper()}  {clip['name'].split(' · ')[0]}"
        action = bpy.data.actions.new(name)
        action.use_fake_user = True
        values = curves(clip,actor,action,rotation,active)
        readback(action,clip,values,rotation)
        action.use_frame_range = True
        action.frame_start = 1
        action.frame_end = clip['frames']
        action.use_cyclic = clip.get('loop', clip['id'] in ('idle','move'))
        for mark in clip.get('marks', []):
            action.pose_markers.new(mark['label']).frame = mark['frame']
        strip = track.strips.new(action.name,start,action)
        strip.extrapolation = 'NOTHING'
        strip.blend_type = 'REPLACE'
        strip.name = action.name
        scene.timeline_markers.new(action.name, frame=start)
        if clip['contact'] >= 0:
            scene.timeline_markers.new('◆ '+clip['id'].upper(), frame=start + clip['contact'])
            action.pose_markers.new('Contact').frame = 1 + clip['contact']
        start += clip['frames']
    scene.frame_start = 1
    scene.frame_end = start-1
    scene.frame_set(1)


def bounds(scene,obj):
    bpy.context.view_layer.update()
    evaluated = obj.evaluated_get(bpy.context.evaluated_depsgraph_get())
    coords = np.array([evaluated.matrix_world @ Vector(p) for p in evaluated.bound_box])
    return coords.min(axis=0), coords.max(axis=0)


def studio(data, actor, obj, scene):
    lo,hi = bounds(scene,obj)
    height = max(.01,hi[2]-lo[2])
    actor.location.z = 0. if data.get('triangleAtlas') else -lo[2] + (.2*height if data['id'] in FLOATERS else 0.)
    lo,hi = bounds(scene,obj)
    aim = Vector((0,0,(hi[2]+lo[2])*.5))
    basis = max(hi[2]-lo[2], hi[0]-lo[0], hi[1]-lo[1])
    span = max(.5, basis)
    collection = bpy.data.collections.new('Studio')
    scene.collection.children.link(collection)
    for label, energy, direction, tint in (
            ('Key', 28, (-.7, -1, 1.1), (1.,.83,.63)),
            ('Fill', 17, (.8,-.5,.6), (.56,.78,1.)),
            ('Rim', 55, (-.35,1,.86), (.41,.76,1.))):
        light = bpy.data.lights.new(label,'AREA')
        light.shape = 'DISK'
        light.energy = energy*span*span
        light.color = tint
        light.size = span*.82
        lamp = bpy.data.objects.new(label,light)
        collection.objects.link(lamp)
        lamp.location = aim + Vector(direction)*span
        lamp.rotation_euler = (aim - lamp.location).to_track_quat('-Z','Y').to_euler()
        lamp.hide_set(True)
    camera = bpy.data.objects.new('Review',bpy.data.cameras.new('Review'))
    collection.objects.link(camera)
    camera.data.type='ORTHO'
    camera.data.ortho_scale = 2.55*span
    camera.location = aim + Vector((.52,-1,.26)).normalized()*span*3
    camera.rotation_euler = (aim-camera.location).to_track_quat('-Z','Y').to_euler()
    camera.hide_set(True)
    scene.camera = camera
    for screen in bpy.data.screens:
        if screen.name not in ('Layout','Animation','Modeling'): continue
        for area in screen.areas:
            if area.type!='VIEW_3D': continue
            view = area.spaces.active
            view.region_3d.view_location = aim
            view.region_3d.view_rotation = camera.rotation_euler.to_quaternion()
            view.region_3d.view_distance = span*1.95
            view.region_3d.view_perspective = 'ORTHO'
            view.shading.type='SOLID'
            view.shading.color_type='TEXTURE' if data.get('triangleAtlas') else 'VERTEX'
            view.shading.background_type='VIEWPORT'
            view.shading.background_color=(.019,.031,.052)
            view.shading.show_cavity=True
            view.shading.cavity_type='WORLD'
            view.shading.cavity_ridge_factor=.65
            view.shading.cavity_valley_factor=.8
            view.overlay.show_overlays = screen.name!='Layout'
    actor['审阅'] = '空格连续播放。时间轴 ◆ 标记发力帧。切换至 Animation 或使用 Alt + Z 透视查看绑定。'
    actor['编辑'] = '非线性动画编辑器中点选片段，按 Tab 进入动作编辑。'
    actor['英雄'] = data['name']


def build(hero):
    data = json.loads((OUT/'raw'/f'{hero}.json').read_text('utf-8'))
    scene = fresh_scene()
    scene.name = data['name']
    actor,rest,rotation=bind(data)
    obj = skin(data, actor, rest)
    animate(data,actor,rotation,scene)
    studio(data,actor,obj,scene)
    path = OUT/'blend'/f'{hero}.blend'
    result = bpy.ops.wm.save_as_mainfile(filepath=str(path), compress=True)
    if 'FINISHED' not in result:
        raise RuntimeError(f'Failed to save {hero}')
    (OUT/'final'/f'{hero}.json').write_text(
        json.dumps(data,ensure_ascii=False,allow_nan=False,separators=(',',':')), encoding='utf8')
    print(hero,len(rest),'bones',len(obj.data.vertices),'vertices',len(data['clips']),'actions',flush=True)


if __name__ == '__main__':
    (OUT/'blend').mkdir(parents=True,exist_ok=True)
    (OUT/'final').mkdir(parents=True,exist_ok=True)
    args = sys.argv[sys.argv.index('--')+1:] if '--' in sys.argv else sys.argv[1:]
    for key in args:
        build(key)
