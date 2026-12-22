// Only joints with two articulated parents qualify. Decorative meshes, toes
// and weapon attachments must never move the torso when picked by mistake.
function poseIKChain(bone) {
  const lower=bone?.parent, upper=lower?.parent;
  if(!upper?.parent)return null;
  const name=bone.name, mid=lower.name, top=upper.name;
  let ok=false;
  if(/^(left|right)_hand$/.test(name)){
    ok=mid===name.replace('_hand','_forearm') && top===name.replace('_hand','_arm');
  }else if(/^(left|right)_foot$/.test(name)){
    ok=mid===name.replace('_foot','_shin') && top===name.replace('_foot','_leg');
  }else if(/^(?:m_spider_ankle|claw)_(left|right)_\d+$/.test(name)){
    ok=mid===name.replace(/ankle|claw/,'knee') && top===name.replace(/ankle|claw/,'leg');
  }else if(/_(ankle|hoof|paw)$/.test(name)){
    const stem=name.slice(0,name.lastIndexOf('_'));
    ok=top===stem+'_leg' && mid===stem+(name.endsWith('_paw')?'_elbow':'_knee');
  }else if(name.endsWith('_pad')){
    ok=top===name.slice(0,-4) && mid===top+'_knee';
  }
  return ok ? [upper,lower,bone] : null;
}

// Analytic two-link drag in the shoulder/hip parent frame. The caller restores
// both local quaternions to their drag-start values before each mouse sample.
// Moving the original bend plane with the aim preserves elbow/knee handedness.
function poseIK(chain,targetWorld,cam) {
  if(!chain || !targetWorld)return false;
  const [upper,lower,end]=chain, parent=upper.parent;
  const s=upper.scale;
  if(s.x<=0 || Math.max(Math.abs(s.x-s.y),Math.abs(s.x-s.z))>1e-6)return false;
  const goal=parent.worldToLocal(targetWorld.clone()).sub(upper.position);
  const u=upper.quaternion.clone().normalize(), l=lower.quaternion.clone().normalize();
  const first=lower.position.clone().multiply(s).applyQuaternion(u);
  const last=end.position.clone().multiply(lower.scale).applyQuaternion(l)
    .multiply(s).applyQuaternion(u);
  const axis=first.clone().add(last);
  const a=first.length(), b=last.length(), distance=goal.length();
  if(!Number.isFinite(a+b+distance) || Math.min(a,b)<1e-7)return false;
  if(goal.distanceToSquared(axis)<1e-16){upper.updateWorldMatrix(false,true);return true;}
  const eps=(a+b)*1e-8;
  // A perfectly folded chain has no shoulder-to-wrist direction. Choose one
  // perpendicular to its first link so the original joint still lies on +pole.
  if(axis.length()<eps){
    const view=cam ? cam.getWorldDirection(new T.Vector3()) : new T.Vector3(0,0,-1);
    const start=first.clone().normalize();
    axis.copy(view).transformDirection(parent.matrixWorld.clone().invert()).projectOnPlane(start);
    if(axis.lengthSq()<1e-10){
      const horizontal=Math.abs(start.x)<.8;
      axis.set(horizontal?1:0,horizontal?0:1,0).projectOnPlane(start);
    }
  }
  axis.normalize();
  const direction=distance>eps ? goal.divideScalar(distance) : axis.clone();
  const pole=first.clone().projectOnPlane(axis);
  if(pole.length()<eps){
    // The rig faces -Z in its native coordinates. In a straight rest pose
    // elbows fold back and knees fold forward.
    pole.set(0,0,end.name.endsWith('_hand')?1:-1).applyQuaternion(u).projectOnPlane(axis);
    if(pole.lengthSq()<1e-10)pole.set(1,0,0).applyQuaternion(u).projectOnPlane(axis);
  }
  pole.normalize();
  const hinge=axis.clone().cross(pole).normalize();
  const swing=new T.Quaternion().setFromUnitVectors(axis,direction);
  // At a 180-degree reversal the shortest arc has no unique rotation axis.
  // Blend towards a half-turn that keeps the original pole instead of snapping.
  const dot=axis.dot(direction);
  if(dot<-.98){
    const turn=new T.Quaternion().setFromAxisAngle(pole,Math.PI);
    turn.premultiply(new T.Quaternion().setFromUnitVectors(axis.clone().negate(),direction));
    swing.slerp(turn,Math.min(1,(-.98-dot)/.0199));
  }
  const d=T.MathUtils.clamp(distance,Math.abs(a-b)+eps,a+b);
  const x=(d*d+(a-b)*(a+b))/(2*d);
  const h=Math.sqrt(Math.max(0,a*a-x*x));
  const firstAngle=Math.atan2(h,x)-Math.atan2(first.dot(pole),first.dot(axis));
  const lastAngle=Math.atan2(-h,d-x)-Math.atan2(last.dot(pole),last.dot(axis));
  const localHinge=hinge.clone().applyQuaternion(u.invert());
  lower.quaternion.premultiply(new T.Quaternion().setFromAxisAngle(localHinge,lastAngle-firstAngle)).normalize();
  upper.quaternion.premultiply(swing.multiply(new T.Quaternion().setFromAxisAngle(hinge,firstAngle))).normalize();
  upper.updateWorldMatrix(false,true);
  return true;
}
