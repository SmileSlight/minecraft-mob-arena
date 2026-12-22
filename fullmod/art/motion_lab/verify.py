"""Open every motion review .blend and evaluate authored keyframes and armature modifiers."""
from pathlib import Path
import bpy
from mathutils import Matrix, Vector, Euler, Quaternion
from math import radians

import json, traceback, time, sys
import numpy as np

BASE=Path(__file__).resolve().parents[3]/'target/motionlab'
solo='--skeleton' in sys.argv or '--pillager' in sys.argv
if solo: BASE=BASE/('pillager-v1' if '--pillager' in sys.argv else 'skeleton-v2')
DEST=BASE/'verification.json'
DEFAULT=[0.,0.,0.,0.,0.,0.,1.,1.,1.,1.]
def read(p): return json.loads(p.read_text('utf8'))
def check(f):
    name=f.stem
    assert bpy.ops.wm.open_mainfile(filepath=str(f),load_ui=False,use_scripts=False)=={'FINISHED'}
    data=read(BASE/'final'/(name+'.json'))
    bones=data['bones']
    keys=list(bones)
    clips=data['clips']
    assert name==data['id']
    assert len(set(c['id'] for c in clips))==len(clips)
    assert [c['id'] for c in (clips[:7] if solo else clips)]==['idle','move','attack','q','w','e','r']
    scene=bpy.context.scene
    actor,=[a for a in scene.objects if a.type=='ARMATURE']
    mesh,=[a for a in scene.objects if a.type=='MESH']
    assert mesh.parent==actor and mesh.matrix_local.is_identity
    assert len(actor.pose.bones)==len(bones) and set(actor.pose.bones.keys())==set(keys)
    mod,=mesh.modifiers
    assert mod.type=='ARMATURE' and mod.object==actor and mod.use_vertex_groups
    assert len(bpy.data.actions)==len(clips)
    assert scene.render.fps==40
    track,=actor.animation_data.nla_tracks
    assert not track.mute and len(track.strips)==len(clips) and len(set(s.action.name for s in track.strips))==len(clips)
    assert scene.frame_end==sum(c['frames'] for c in clips)
    nverts=len(mesh.data.vertices)
    assert nverts==sum(len(b['boxes']) for b in bones.values())*8
    assert len(mesh.data.polygons)==nverts//8*6
    assert mesh.data.color_attributes.active_color.name=='Costume'
    by_key={k:i for i,k in enumerate(keys)}
    group_to_bone=np.array([by_key[g.name] for g in mesh.vertex_groups])
    owner=np.empty(nverts,dtype=np.int32)
    for i,v in enumerate(mesh.data.vertices):
        g,=v.groups
        assert g.weight==1.0
        owner[i]=group_to_bone[g.group]
    assert all(actor.data.bones[keys[i]].use_deform for i in np.unique(owner))
    local=np.empty((nverts,4),dtype=np.float64)
    local[:,3]=1.
    cur=0
    states=[]
    for k,b in bones.items():
        assert (actor.data.bones[k].parent.name if actor.data.bones[k].parent else None)==b['parent']
        rot=Euler(tuple(map(radians,b['rotation'])),'XYZ').to_matrix().to_4x4()
        states.append((k,rot,Vector(b['offset']),by_key[b['parent']] if b['parent'] else None))
        m=8*len(b['boxes'])
        if m:
            assert np.all(owner[cur:cur+m]==by_key[k])
            local[cur:cur+m,:3]=np.array([box['v'] for box in b['boxes']]).reshape(-1,3)/16
        cur+=m
    pbs=[actor.pose.bones[k] for k in keys]
    max_matrix=0.
    max_vertex=0.
    max_curve=0.
    nframes=nmat=nbee=ncurve=nkey=nsample=0
    start=1
    for segment,c in zip(track.strips,clips):
        size=c['frames']
        assert segment.frame_start==start and segment.frame_end==start+size-1
        assert segment.action_slot is not None and segment.action.use_fake_user and not segment.mute
        assert c['id'].upper() in segment.action.name
        at=c['contact'] if c['contact']>=0 else size//2
        assert 0<=at<size
        curves=segment.action.fcurves
        assert len(curves)>0
        shape=np.tile(np.array([0.,0.,0.,1.,0.,0.,0.,1.,1.,1.]),(len(keys),1))
        for curve in curves:
            assert curve.is_valid and not curve.mute and len(curve.keyframe_points) in (2,size)
            key=curve.group.name
            path=curve.data_path.split('.')[-1]
            col={'location':0,'rotation_quaternion':3,'scale':7}[path]+curve.array_index
            shape[by_key[key],col]=curve.evaluate(at+1)
            ncurve+=1
            nkey+=len(curve.keyframe_points)
        for frame in range(size):
            scene.frame_set(start+frame)
            nframes+=1
            mats=[]
            for j,(key,rot,offset,parent) in enumerate(states):
                v=c['tracks'][key][frame] if key in c['tracks'] else DEFAULT
                quat=Quaternion((v[6],v[3],v[4],v[5])).normalized()
                m=rot@quat.to_matrix().to_4x4()@Matrix.Diagonal(tuple(v[7:])+(1,))
                m.translation=(offset+Vector(v[:3]))/16.
                if parent is None:m.translation-=Vector((0,1.5,0))
                else:m=mats[parent]@m
                mats.append(m)
            want=np.array(mats,dtype=np.float64)
            actual=np.array([x.matrix for x in pbs],dtype=np.float64)
            err=float(np.max(np.abs(want-actual)))
            assert np.isfinite(err) and err<.00025,(c['id'],frame,'matrix',err)
            nmat+=len(keys)
            max_matrix=max(max_matrix,err)
            if frame==at:
                active=np.array([list(p.location)+list(p.rotation_quaternion)+list(p.scale) for p in pbs])
                err=float(np.max(np.abs(shape-active)))
                assert np.isfinite(err) and err<.00025,(c['id'],frame,'fcurve',err)
                max_curve=max(max_curve,err)
                nbee+=1
            evaluate=mesh.evaluated_get(bpy.context.evaluated_depsgraph_get())
            positions=np.empty((nverts,3),dtype=np.float32)
            evaluate.data.vertices.foreach_get('co',positions.ravel())
            predicted=np.einsum('ijk,ik->ij',want[owner,:3],local)
            err=float(np.max(np.abs(positions-predicted)))
            assert np.isfinite(err) and err<.00025,(c['id'],frame,'mesh',err)
            max_vertex=max(max_vertex,err)
            nsample+=nverts
        start+=size
    return dict(name=name,bones=len(keys),vertices=nverts,groups=len(mesh.vertex_groups),actions=len(clips),time_frames=start-1,evaluated_frames=nframes,bone_matrices=nmat,playback_samples=nbee,vertex_samples=nsample,curves=ncurve,authored_keys=nkey,worst_matrix=max_matrix,worst_vertex=max_vertex,worst_curve=max_curve)

start_time=time.time()
files=sorted((BASE/'blend').glob('*.blend'))
assert len(files)==(1 if solo else 53)
rows=[];failed={}
for f in files:
    try:
        rows.append(check(f))
        print('CHECK',len(rows),f.stem,rows[-1]['worst_vertex'],flush=True)
    except Exception as e:
        failed[f.stem]=traceback.format_exc()
        print('FAIL',f.stem,failed[f.stem],flush=True)
summary={k:(max(row[k]for row in rows) if k.startswith('worst') else sum(row[k]for row in rows)) for k in rows[0] if k!='name'} if rows else {}
summary.update(opened=len(files),passed=len(rows),blender=bpy.app.version_string,seconds=time.time()-start_time)
result=dict(summary=summary,rows=rows,failed=failed)
DEST.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf8')
print(summary,flush=True)
if failed:sys.exit(1)
