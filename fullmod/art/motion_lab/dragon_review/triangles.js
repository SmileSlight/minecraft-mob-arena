// Native costume surfaces share the same bone groups as the pose editor.
// The actor cache holds decoded images, never GPU resources.
const dragonTriangles=(()=>{
 const images=new WeakMap();
 let texture,standard,fast,glow,depth;
 const seams=[],parts=[];
 const a=new T.Vector3(),b=new T.Vector3(),c=new T.Vector3(),inverse=new T.Matrix4();
 async function prepare(actor){
   if(!actor.triangleAtlas)return;
   let entry=images.get(actor);
   if(!entry){
     const image=new Image();
     image.src=actor.triangleAtlas;
     images.set(actor,entry={image,ready:image.decode()});
   }
   await entry.ready;
 }
 function begin(actor){
   if(!actor.triangleAtlas)return;
   texture=new T.Texture(images.get(actor).image);
   // The client stores V in top-to-bottom image coordinates.
   texture.flipY=false;
   texture.colorSpace=T.SRGBColorSpace;
   texture.needsUpdate=true;
   const surface={map:texture,side:T.DoubleSide};
   standard=new T.MeshStandardMaterial({...surface,roughness:.72,metalness:.03});
   fast=new T.MeshLambertMaterial(surface);
   glow=new T.MeshBasicMaterial(surface);
   // Three's shared depth pass retains the last sampler when the next
   // character has no texture. Isolate the dragon's sampler and lifetime.
   depth=new T.MeshDepthMaterial({depthPacking:T.RGBADepthPacking});
 }
 function materials(){return [isLight()?fast:standard,glow]}
 function dispose(){
   seams.length=parts.length=0;
   if(!texture)return;
   texture.dispose();standard.dispose();fast.dispose();glow.dispose();depth.dispose();
   texture=standard=fast=glow=depth=null;
 }
 function attach(bone,parent){
   if(!bone.triangles)return;
   // Each big-endian face holds three (x,y,z,u,v) tuples and a glow flag.
   const stride=61;
   const bytes=Uint8Array.fromBase64?Uint8Array.fromBase64(bone.triangles):
     Uint8Array.from(atob(bone.triangles),c=>c.charCodeAt(0));
   if(!texture||bytes.length%stride)throw Error('末影龙网格数据不完整');
   const src=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
   const vertices=bytes.length/stride*3;
   const position=new Float32Array(vertices*3),uv=new Float32Array(vertices*2);
   const remap=bone.jointCorners?.length?new Uint32Array(vertices):null;
   // Group the faces into at most two draws per bone. Keep UV seams and
   // authored face normals by leaving triangle vertices unshared.
   let lit=0;
   for(let i=60;i<bytes.length;i+=stride)if(!bytes[i])lit+=3;
   let nextLit=0,nextGlow=lit;
   for(let i=0;i<bytes.length;i+=stride){
     for(let j=i;j<i+60;j+=20){
       const v=bytes[i+60]?nextGlow++:nextLit++;
       if(remap)remap[(i/stride)*3+(j-i)/20]=v;
       position[v*3]=src.getFloat32(j,false);
       position[v*3+1]=src.getFloat32(j+4,false);
       position[v*3+2]=src.getFloat32(j+8,false);
       uv[v*2]=src.getFloat32(j+12,false);
       uv[v*2+1]=src.getFloat32(j+16,false);
     }
   }
   const geometry=new T.BufferGeometry();
   geometry.setAttribute('position',new T.BufferAttribute(position,3));
   geometry.setAttribute('uv',new T.BufferAttribute(uv,2));
   if(lit)geometry.addGroup(0,lit,0);
   if(lit<vertices)geometry.addGroup(lit,vertices-lit,1);
   geometry.computeVertexNormals();
   const mesh=new T.Mesh(geometry,materials());
   mesh.customDepthMaterial=depth;
   mesh.castShadow=mesh.receiveShadow=true;
   mesh.userData.dragonSurface=true;
   parent.add(mesh);
   if(remap)bindSeams(mesh,bone.jointCorners,remap);
 }
 function bindSeams(mesh,corners,remap){
   const geometry=mesh.geometry,{position,normal}=geometry.attributes;
   const grouped=new Map(),faces=new Set(),moving=new Uint8Array(position.count);
   for(const [source,index] of corners){
     const v=remap[source];
     let binding=grouped.get(index);
     if(!binding){
       // Each bone gets one vote, independent of how many triangles or UV
       // islands share a corner. Always start from immutable bind positions.
       const joint=seams[index]??={count:0,point:new T.Vector3()};
       joint.count++;
       binding={joint,rest:new T.Vector3().fromBufferAttribute(position,v),vertices:[]};
       grouped.set(index,binding);
     }
     binding.vertices.push(v);
     moving[v]=1;
     faces.add(v-v%3);
   }
   const fixed=new T.Box3();
   for(let v=0;v<position.count;v++)if(!moving[v])fixed.expandByPoint(a.fromBufferAttribute(position,v));
   geometry.boundingBox=fixed.clone();
   geometry.boundingSphere=new T.Sphere();
   position.setUsage(T.DynamicDrawUsage);normal.setUsage(T.DynamicDrawUsage);
   parts.push({mesh,fixed,position,normal,groups:[...grouped.values()],faces:[...faces]});
 }
 function stitch(boundsOnly=false){
   if(!parts.length)return;
   for(const joint of seams)joint.point.set(0,0,0);
   for(const part of parts)for(const group of part.groups){
     group.joint.point.add(a.copy(group.rest).applyMatrix4(part.mesh.matrixWorld));
   }
   for(const joint of seams)joint.point.divideScalar(joint.count);
   for(const {mesh,position,normal,fixed,groups,faces} of parts){
     const geometry=mesh.geometry,box=geometry.boundingBox.copy(fixed);
     inverse.copy(mesh.matrixWorld).invert();
     for(const group of groups){
       a.copy(group.joint.point).applyMatrix4(inverse);
       box.expandByPoint(a);
       if(!boundsOnly)for(const v of group.vertices)position.setXYZ(v,a.x,a.y,a.z);
     }
     if(boundsOnly)continue;
     box.getBoundingSphere(geometry.boundingSphere);
     // Rigid interior faces need no recalculation. Update only triangles
     // touching a seam and retain the client's flat shading and original UVs.
     for(const i of faces){
       a.fromBufferAttribute(position,i);
       b.fromBufferAttribute(position,i+1).sub(a);
       c.fromBufferAttribute(position,i+2).sub(a);
       b.cross(c).normalize();
       for(let v=i;v<i+3;v++)normal.setXYZ(v,b.x,b.y,b.z);
     }
     position.needsUpdate=normal.needsUpdate=true;
   }
 }
 return {prepare,begin,dispose,attach,materials,stitch};
})();

// Never apply transforms recorded on the old cuboid rig. On the shared
// pages, keep its rows intact for anyone still using the old viewer.
function dragonPoseStore(storage){
 const rig='ender_dragon-client-v2';
 const separate=solo?storage:storage+':'+rig;
 const dragon=id=>/^ender_dragon(?:_grounded)?\//.test(id);
 const subset=(rows,include)=>Object.fromEntries(Object.entries(rows).filter(([id,r])=>include(id,r)));
 const compatible=rows=>subset(rows,(id,r)=>!dragon(id)||r?.rig===rig);
 const get=key=>JSON.parse(localStorage.getItem(key)||'{}');
 function put(key,rows){
   const value=JSON.stringify(rows);
   if((localStorage.getItem(key)||'{}')!==value)localStorage.setItem(key,value);
 }
 if(solo&&studioEdition===rig){
   try{
     // Copy once, so deleting a migrated note cannot bring it back on reload.
     if(localStorage.getItem(noteStore)===null){
       notes=subset(get('motion-review-ender_dragon-v1'),dragon);
       if(Object.keys(notes).length)localStorage.setItem(noteStore,JSON.stringify(notes));
     }
   }catch{}
 }
 return {
   compatible,
   tag:id=>dragon(id)?{rig}:{},
   watches:key=>key===storage||key===separate,
   read(){
     const current=compatible(subset(get(separate),dragon));
     return solo?current:{...subset(get(storage),id=>!dragon(id)),...current};
   },
   save(rows){
     put(separate,subset(rows,dragon));
     if(!solo)put(storage,{...subset(get(storage),dragon),...subset(rows,id=>!dragon(id))});
   }
 };
}
