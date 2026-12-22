// Keep detached projectiles and invisible emitters out of framing and IK handles.
const projectile=/^fx_|^bolt_|^arrow$|^projectile|^bone_blade$|^rain_arrow$|^smoke_ball$|^boomerang|^gel_seed|^bottle$|^vial$|^coin$|^shadow_brick$/;
const clipHull=new WeakMap();
function hull(c){
 const old=clipHull.get(c);
 if(old)return old;
 const meshes=[];
 player.traverse(o=>{
   if(!o.isMesh||o.parent.userData.transient)return;
   const geo=o.geometry;
   if(!geo.boundingBox)geo.computeBoundingBox();
   meshes.push(o)
 });
 // Compute the rig once per sample, never re-pose for camera orbit or a
 // viewport resize. Store only projected world boxes, not meshes or tracks.
 const times=new Set(),n=Math.min(18,c.frames-1);
 for(let j=0;j<=n;j++)times.add(j/n);
 if(c.contact>=0)times.add(c.contact/(c.frames-1));
 for(const mark of c.marks||[])if(mark.frame>0&&mark.frame<=c.frames)times.add((mark.frame-1)/(c.frames-1));
 const bounds=new T.Box3(),extent=new T.Box3(),sampleBoxes=[];
 for(const u of times){
   apply(c,u);
   for(const o of meshes){
     if(!o.parent.visible)continue;
     extent.copy(o.geometry.boundingBox).applyMatrix4(o.matrixWorld);
     if(extent.isEmpty())continue;
     const a=extent.min,b=extent.max;
     if((b.x-a.x)+(b.y-a.y)+(b.z-a.z)<.0002)continue;
     sampleBoxes.push(a.x,a.y,a.z,b.x,b.y,b.z);
     bounds.union(extent)
   }
 }
 if(bounds.isEmpty())bounds.set(v(-1,0,-1),v(1,3.8,1));
 const result={bounds,boxes:new Float32Array(sampleBoxes)};
 clipHull.set(c,result);return result
}
function frame(){
 if(!clip)return;
 const {bounds,boxes}=hull(clip);
 aim=(bounds.min.y+bounds.max.y)*.5;
 focusX=focusZ=0;
 setCam();
 const view=new T.Matrix4().makeRotationFromQuaternion(cam.quaternion).transpose()
   .multiply(new T.Matrix4().makeTranslation(0,-aim,0));
 const ty=Math.tan(cam.fov*rad*.5)*.89,tx=ty*cam.aspect;
 const b=new T.Box3();
 baseDist=Math.max(7.45,(bounds.max.y-bounds.min.y)*2.25);
 for(let j=0;j<boxes.length;j+=6){
   b.min.fromArray(boxes,j);b.max.fromArray(boxes,j+3);b.applyMatrix4(view);
   baseDist=Math.max(baseDist,b.max.z+Math.max(Math.max(b.max.x,-b.min.x)/tx,Math.max(b.max.y,-b.min.y)/ty))
 }
 dist=baseDist;setCam()
}
function home(){
 theta=key==='pillager'?-.22:key.startsWith('ender_dragon')?-.44:
  ['archery','melee'].includes(CATALOG[key].style)?-.89:-.62;
 phi=key==='ender_dragon'?.69:key==='phantom'?.50:key==='pillager'?.365:.208;
 frame()
}
