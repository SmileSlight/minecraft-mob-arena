"""Blender 4.5 glTF -> evaluated world-space triangles, corner UVs and embedded sRGB images."""
from pathlib import Path
import argparse
import json
import struct
import bpy
import numpy as np

SOURCES = {'rift':'5v5_game_map.glb','abyss':'howling_abyss_spring_map_fan_art.glb'}


def extract(file, out):
    out.mkdir(parents=True, exist_ok=True)
    with file.open('rb') as src:
        magic, version, _, size, _ = struct.unpack('<5I',src.read(20))
        assert magic == 0x46546c67 and version==2
        gltf = json.loads(src.read(size))
        src.read(8)
        binary=src.read()
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(file),merge_vertices=False)
    materials=gltf['materials']
    metadata=[]
    for i,mat in enumerate(materials):
        pbr=mat.get('pbrMetallicRoughness',{})
        entry={'name':mat['name'],'factor':pbr.get('baseColorFactor',[1,1,1,1])}
        for kind,slot in [('color',pbr.get('baseColorTexture')),('emission',mat.get('emissiveTexture'))]:
            if not slot: continue
            img=gltf['images'][gltf['textures'][slot['index']]['source']]
            view=gltf['bufferViews'][img['bufferView']]
            pos=view.get('byteOffset',0)
            entry[kind]=f'{i}-{kind}.tex'
            (out/entry[kind]).write_bytes(binary[pos:pos+view['byteLength']])
        metadata.append(entry)
    ids={m['name']:i for i,m in enumerate(materials)}
    parts=[]; names=[]
    for ob in bpy.context.scene.objects:
        if ob.type!='MESH':continue
        mesh=ob.data
        mesh.calc_loop_triangles()
        count=len(mesh.loop_triangles)
        v=np.zeros(3*len(mesh.vertices),np.float32)
        mesh.vertices.foreach_get('co',v)
        mat=np.array(ob.matrix_world)
        xyz=(v.reshape(-1,3)@mat[:3,:3].T+mat[:3,3])[:,[0,2,1]]
        xyz[:,2]*=-1
        vert=np.empty(count*3,np.int32)
        mesh.loop_triangles.foreach_get('vertices',vert)
        loops=np.empty(count*3,np.int32)
        mesh.loop_triangles.foreach_get('loops',loops)
        uv=np.zeros(2*len(mesh.loops),np.float32)
        if mesh.uv_layers.active:mesh.uv_layers.active.data.foreach_get('uv',uv)
        uv=uv.reshape(-1,2)[loops]
        uv[:,1]=1-uv[:,1]
        mi=np.zeros(count,np.int32)
        mesh.loop_triangles.foreach_get('material_index',mi)
        mi=np.array([ids[slot.material.name] for slot in ob.material_slots])[mi]
        parts.append(np.column_stack([xyz[vert].reshape(-1,9),uv.reshape(-1,6),mi,np.full(count,len(names))]))
        names.append(ob.name)
    data=np.vstack(parts).astype(np.float32)
    np.save(out/'mesh.npy',data)
    (out/'materials.json').write_text(json.dumps(metadata,ensure_ascii=False,indent=2),'utf8')
    (out/'objects.json').write_text(json.dumps(names,ensure_ascii=False,indent=2),'utf8')
    print(file, len(data),data[:,:9].reshape(-1,3).min(0),data[:,:9].reshape(-1,3).max(0),flush=True)


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('downloads',type=Path)
    parser.add_argument('work',type=Path)
    args=parser.parse_args()
    for key,filename in SOURCES.items():extract(args.downloads/filename,args.work/key)
