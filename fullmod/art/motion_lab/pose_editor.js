// Delta pose tracks live separately from both the original clips and the text notes.
const editor=(()=>{
 const canvas=$('rigCanvas'),ctx=canvas.getContext('2d'),aside=document.querySelector('aside');
 const identity=[0,0,0,0,0,0,1],storage=solo?'motion-pose-'+studioEdition:'motion-pose-v1',format='mobarena-pose-v1';
 const positions=new Map(),history=new Map(),hitTest=new T.Raycaster(),sliders=[];
 let active=false,original=false,handles=true,selected='',hover='',mode='auto',motionId='',frameSet=[],keys=[],locks={},motions={};
 let action=null,draft=null,clipboard=null,bases=null,timer,visible=[],lastFrame=-1,notSaved=false,notesPending=false;
 const fnum=()=>Math.round(t*(clip.frames-1))+1;
 const round=n=>Math.round(n*1e7)/1e7;
 const copy=a=>JSON.parse(JSON.stringify(a));
 const total=()=>Object.values(motions).reduce((n,r)=>n+r.keys.length,0);
 const label=b=>boneLabel(b,key);
 const joint=()=>nodes[selected];
 const poseAt=()=>keys.find(k=>k.frame===fnum());
 const steps=()=>history.get(motionId);
 const foundation=()=>clip.id==='idle'?keys.find(k=>k.idleBase===true):undefined;
 const endpoint=(k,count=clip.frames)=>k.frame===1||k.frame===count;
 const tag=(id,txt)=>{if($(id).textContent!==txt)$(id).textContent=txt};
 function toast(text,warn=false){
  clearTimeout(timer);tag('flash',text);$('flash').hidden=false;
  $('flash').classList.toggle('warn',warn);
  timer=setTimeout(()=>$('flash').hidden=true,warn?8200:2350)
 }
 try{motions=JSON.parse(localStorage.getItem(storage)||'{}')}catch{}
 function save(){
  try{localStorage.setItem(storage,JSON.stringify(motions));notSaved=false}
  catch{notSaved=true;toast('本机存储不足。请立即导出动作和批注，刷新会丢失未导出的修改。',true)}
 }
 // Snapshot only the selected local transforms. A grip follows its forearm,
 // while children such as the bow string, limbs and projectile retain playback.
 const lockCount=()=>Object.keys(locks).length;
 const hasPose=()=>keys.length>0||lockCount()>0;
 const totalText=()=>{
   const n=Object.values(motions).reduce((s,r)=>s+Object.keys(r.locks||{}).length,0);
   return total()+' 帧'+(n?' · '+n+' 锁':'')
 };
 function isThrown(){
   return (key==='drowned'&&clip.id==='q')||(key==='skeleton_horse_rider'&&clip.id==='w')
 }
 function held(){
   const hand=nodes.weapon?.parent;
   if(!hand||!/_hand$/.test(hand.name))return null;
   const bow=!!nodes.bow_string_top,crossbow=!!nodes.bow_string_left||key==='pillager';
   const name=bow?'握弓手＋弓':crossbow?'握弩手＋弩':'手掌＋武器';
   return {name,hand:hand.name,bones:[hand.name,'weapon'],bow,crossbow}
 }
 function lockTarget(){
   const grip=held();
   if(grip)return isThrown()?{name:'持械手掌',bones:[grip.hand]}:grip;
   return {name:'此骨骼',bones:[selected]}
 }
 function updateLockBar(){
   if(!joint()||!clip)return;
   const quick=lockTarget(),all=quick.bones.every(n=>locks[n]);
   const count=lockCount(),frozen=!!locks[selected];
   tag('lockGrip',(all?'解锁':'固定')+quick.name);
   $('lockGrip').setAttribute('aria-pressed',String(all));
   $('lockGrip').title=quick.bones.map(label).join(' ＋ ')+' · 仅限当前动作';
   tag('lockMore',count?'组合管理 '+count:'自定义组合');
   const names=Object.keys(locks).map(label);
   const chain=mode==='auto'?poseIKChain(joint()):null;
   const parts=chain?chain.slice(0,2):[joint()];
   const blocked=parts.some(b=>locks[b.name]);
   for(const pair of sliders)for(const input of pair)input.disabled=frozen;
   $('resetBone').disabled=blocked;
   $('lockInfo').classList.toggle('live',count>0);
   let hint=isThrown()?'武器会飞出，快捷固定只锁手掌。':quick.bow?'只锁手腕和弓柄，仍可抬臂、拉弦。':quick.crossbow?'固定握弩的手腕和弩托。弩弦和弹仓仍可活动。':'仅作用于当前动作，可自由组合。';
   if(count){
     hint='已固定 '+names.slice(0,3).join('、')+(count>3?' 等 '+count+' 处':'');
     if(frozen&&chain&&!blocked)hint+=' · 可联动抬臂';
     else if(frozen||blocked)hint+=' · 解锁后可修改'
   }
   $('lockInfo').title=names.join('、');
   tag('lockInfo',hint)
 }
 function setLocks(names){
   finish();beginEdit();
   // Read the displayed pose even if the click happens before another render.
   apply(clip,t);pose(t);
   const result={};
   for(const n of names){
     if(locks[n]){result[n]=locks[n];continue}
     const b=nodes[n];
     const local=b.position.clone().sub(b.offset);
     const rotation=b.bind.clone().invert().multiply(b.quaternion).normalize();
     result[n]={frame:fnum(),transform:[...local.toArray(),...rotation.toArray()].map(round)}
   }
   commit(keys,result);render();
   if(!notSaved)toast(names.size?'已在「'+clip.name+'」固定 '+names.size+' 处，按空格回放':'已解除固定，保留原关键帧')
 }
 $('lockGrip').onclick=()=>{
   const wanted=new Set(Object.keys(locks)),group=lockTarget().bones;
   const remove=group.every(n=>wanted.has(n));
   for(const n of group)if(remove)wanted.delete(n);else wanted.add(n);
   setLocks(wanted)
 };
 const lockDialog=$('lockDialog');
 let picked=new Set();
 function drawPicks(){
   const list=$('lockPicks'),query=$('findJoint').value.trim().toLowerCase();
   list.replaceChildren();
   for(const [level,title] of [[2,'主要关节'],[1,'装备与次级关节'],[0,'模型细节']]){
     const items=bones.filter(b=>bonePriority(b.name,key)===level&&
       (label(b.name)+' '+b.name).toLowerCase().includes(query));
     if(!items.length)continue;
     const hdr=document.createElement('b');hdr.textContent=title;list.append(hdr);
     for(const b of items){
       const el=document.createElement('label'),input=document.createElement('input');
       input.type='checkbox';input.value=b.name;input.checked=picked.has(b.name);
       input.onchange=()=>{if(input.checked)picked.add(b.name);else picked.delete(b.name);updatePicks()};
       el.append(input,label(b.name));
       el.title=locks[b.name]?'已固定 · 来自第 '+locks[b.name].frame+' 帧':'取当前帧的位置与角度';
       list.append(el)
     }
   }
   if(!list.children.length)list.textContent='没有匹配的骨骼';
   list.scrollTop=0;updatePicks()
 }
 function updatePicks(){
   tag('lockStats','已选 '+picked.size+' 处');
   for(const btn of $('presets').children){
     const on=btn.parts.every(n=>picked.has(n));btn.classList.toggle('on',on);btn.setAttribute('aria-pressed',String(on))
   }
   const special=Array.from(picked).some(n=>/^(arrow|bone_blade|rain_arrow|coin|bottle|shadow_brick|bow_string.*)$/.test(n)||solo&&projectile.test(n))||isThrown()&&picked.has('weapon');
   $('lockWarning').hidden=!special;
   if(special)tag('lockWarning','选中了弓弦或投掷部件，固定后可能影响拉弦或飞行轨迹。');
   tag('confirmLocks',picked.size?'应用到整个动作':'解除本动作固定');
   $('confirmLocks').disabled=picked.size===0&&!lockCount()
 }
 function preset(text,parts){
   if(parts.some(n=>!nodes[n]))return;
   const btn=document.createElement('button');btn.textContent=text;btn.parts=parts;
   btn.title=parts.map(label).join(' ＋ ');
   btn.onclick=()=>{
    const remove=parts.every(x=>picked.has(x));
    for(const part of parts)if(remove)picked.delete(part);else picked.add(part);
    for(const input of $('lockPicks').querySelectorAll('input'))input.checked=picked.has(input.value);
    updatePicks()
   };
   $('presets').append(btn)
 }
 $('lockMore').onclick=()=>{
   finish();beginEdit();
   picked=new Set(Object.keys(locks));$('presets').replaceChildren();$('findJoint').value='';
   tag('lockFor',data.name+'　/　'+(solo?clip.name:clip.effect?.name||clip.name));
   tag('lockFrame','第 '+fnum()+' 帧');
   const grip=held();
   if(grip&&!isThrown()){
     preset(grip.name,grip.bones);
     const wrist=nodes[grip.hand],elbow=wrist.parent;
     preset(grip.bow?'整条持弓臂＋弓':grip.crossbow?'握弩臂＋连弩':'持械臂＋武器',[elbow.parent.name,elbow.name,...grip.bones]);
     if(studioHero==='pillager'){
       preset('托弩臂',['left_arm','left_forearm','left_hand']);
       preset('双臂＋连弩',['left_arm','left_forearm','left_hand','right_arm','right_forearm',...grip.bones])
     }
   }
   preset('当前骨骼',[selected]);
   if(joint().parent!==player&&joint().parent.name!=='root')preset('当前＋上级',[selected,joint().parent.name]);
   preset('双手',['left_hand','right_hand']);
   preset('双脚',['left_foot','right_foot']);
   preset('头颈',['head','neck']);
   preset('双翼',['wing_left','wing_right']);
   preset('尾针',['stinger_base','stinger']);
   preset('尾鳍',['tail_2','tail_fin']);
   preset('双掌',['gel_arm_left','gel_palm_left','gel_arm_right','gel_palm_right']);
   preset('双拳',['cuff_left','basalt_fist_left','cuff_right','basalt_fist_right']);
   drawPicks();lockDialog.showModal();lockDialog.scrollTop=0
 };
 $('findJoint').oninput=drawPicks;
 $('clearLocks').onclick=()=>{picked.clear();drawPicks()};
 $('confirmLocks').onclick=()=>{lockDialog.close();setLocks(picked)};
 $('cancelLocks').onclick=()=>lockDialog.close();
 function rebuild(){
  keys=motions[motionId]?.keys||[];
  locks=motions[motionId]?.locks||{};
  frameSet=keys.slice();
  // A foundation is a correction over the existing idle. Mirror an explicit
  // seam key if present. Neither synthetic endpoint is saved as a user key.
  const base=foundation();
  const seam=base?(keys.find(k=>endpoint(k))||base).bones:{};
  for(const frame of [1,clip.frames]){
   if(!keys.some(k=>k.frame===frame))frameSet.push({frame,bones:seam})
  }
  frameSet.sort((a,b)=>a.frame-b.frame);
  lastFrame=-1;
 }
 const qa=q(),qb=q();
 function corrections(frame){
  if(!keys.length)return {};
  if(keys.length===1&&keys[0].idleBase&&clip.id==='idle')return keys[0].bones;
  let j=1;
  while(j<frameSet.length-1&&frameSet[j].frame<frame)j++;
  const a=frameSet[j-1],b=frameSet[j];
  if(frame<=a.frame)return a.bones;
  if(frame>=b.frame)return b.bones;
  const u=(frame-a.frame)/(b.frame-a.frame),mix=u*u*(3-2*u),result={};
  for(const name of new Set([...Object.keys(a.bones),...Object.keys(b.bones)])){
   const x=a.bones[name]||identity,y=b.bones[name]||identity;
   const rot=qa.fromArray(x,3).normalize().slerp(qb.fromArray(y,3).normalize(),mix);
   result[name]=[x[0]+(y[0]-x[0])*mix,x[1]+(y[1]-x[1])*mix,x[2]+(y[2]-x[2])*mix,rot.x,rot.y,rot.z,rot.w];
  }
  return result
 }
 function pose(u){
  if(original||(!draft&&!hasPose()))return;
  const offsets=draft||corrections(u*(clip.frames-1)+1);
  for(const name in offsets){
   const b=nodes[name];if(!b?.isGroup)continue;
   const a=offsets[name];
   b.position.x+=a[0];b.position.y+=a[1];b.position.z+=a[2];
   b.quaternion.multiply(qa.fromArray(a,3).normalize())
  }
  for(const n in locks){
   const b=nodes[n],x=locks[n].transform;
   b.position.fromArray(x).add(b.offset);
   b.quaternion.copy(b.bind).multiply(qa.fromArray(x,3).normalize())
  }
  player.updateMatrixWorld(true)
 }
 function storeRecord(next,nextLocks){
  if(!next.length&&!Object.keys(nextLocks).length)delete motions[motionId];
  else motions[motionId]={hero:key,heroName:data.name,action:clip.id,actionName:clip.name,skillId:clip.skillId,
    frames:clip.frames,fps:clip.fps,keys:next,locks:nextLocks};
  save();rebuild();listKeys();refresh();dirty=true
 }
 function commit(next,nextLocks=locks){
  const h=steps();h.undo.push({keys,locks,frame:fnum()});if(h.undo.length>50)h.undo.shift();h.redo=[];
  storeRecord(next,nextLocks)
 }
 function record(offsets){
  const bones={};
  for(const [name,arr] of Object.entries(offsets)){
    if(!arr.every(Number.isFinite))throw new Error('关节参数无效');
    const qv=q().fromArray(arr,3).normalize();
    if(qv.w<0)qv.set(-qv.x,-qv.y,-qv.z,-qv.w);
    const values=[...arr.slice(0,3),...qv.toArray()].map(round);
    if(values.some((x,i)=>Math.abs(x-identity[i])>1e-6))bones[name]=values
  }
  const base=foundation(),seam=base&&keys.find(k=>endpoint(k));
  const frame=seam&&[1,clip.frames].includes(fnum())?seam.frame:fnum();
  const view={yaw:round(theta),pitch:round(phi),zoom:round(dist/baseDist)};
  const next=keys.filter(k=>k.frame!==frame);
  const entry={frame,bones,view,selected};
  if(base?.frame===frame)entry.idleBase=true;
  next.push(entry);
  commit(next.sort((a,b)=>a.frame-b.frame))
 }
 function historyStep(back){
  finish();const h=steps(),src=back?h.undo:h.redo,dest=back?h.redo:h.undo;if(!src.length)return;
  const old=src.pop();
  dest.push({keys,locks,frame:old.frame});compare(false);
  storeRecord(old.keys,old.locks);jump(old.frame);
 }
 function jump(f){
  finish();seek((f-1)/(clip.frames-1))
 }
 function compare(enabled){
  finish();original=enabled;$('compare').setAttribute('aria-pressed',String(enabled));
  tag('compare',enabled?'正在看原动作 · 返回修改':'对比原动作');
  lastFrame=-1;dirty=true
 }
 function beginEdit(){
  if(!active||!clip)return false;
  if(original)compare(false);
  if(playing||Math.abs(t*(clip.frames-1)-Math.round(t*(clip.frames-1)))>1e-5)jump(fnum());
  return true
 }
 function displayBase(){
  $('idleTools').hidden=clip.id!=='idle';
  if(clip.id!=='idle')return;
  const base=foundation(),both=keys.filter(k=>endpoint(k)).length>1;
  $('idleBase').disabled=!keys.length||both;
  $('idleBase').setAttribute('aria-pressed',String(!!base));
  tag('idleBase',base?'已应用第 '+base.frame+' 帧 · 取消基础姿势':'设为基础姿势');
  tag('idleHint',base?(keys.length===1?'整段沿用该姿势，保留呼吸和摆动。':'保留其他关键帧，首尾共用同一姿势。'):
    both?'首尾各有一个关键帧。请先保留其中一个。':
    keys.length>1?'点选一个帧号设为基础，其他帧保留。':'只摆一帧，就可以预览整段待机。');
 }
 $('idleBase').onclick=()=>{
  if(clip.id!=='idle'||!keys.length)return;
  finish();beginEdit();
  const base=foundation(),target=base||(keys.length===1?keys[0]:poseAt());
  if(!target){toast('请先点选要作为基础姿势的帧号');return}
  if(!base&&!Object.keys(target.bones).length){toast('这帧尚未改动。先拖动关节摆出你想要的姿势。');return}
  commit(keys.map(k=>{
   if(k!==target)return k;
   const next={...k};
   if(base)delete next.idleBase;else next.idleBase=true;
   return next
  }));
  jump(target.frame);
  if(!base)play(true);
  if(!notSaved)toast(base?'已取消基础姿势，原关键帧仍保留':'已套用基础姿势，正在循环预览');
 };
 function listKeys(){
  displayBase();
  const count=total();
  tag('keyTotal',totalText());tag('poseCount',totalText());
  updateLockBar();
  const timeline=$('poseTrack'),list=$('posesList');
  timeline.replaceChildren();list.replaceChildren();
  if(!keys.length)list.textContent='拖动关节后松手，自动存为关键帧。';
  for(const k of keys){
   const btn=document.createElement('button');
   btn.textContent=k.frame;btn.title='第 '+k.frame+' 帧 · '+Object.keys(k.bones).length+' 根骨骼修正';
   if(k.idleBase){
    btn.classList.add('foundation');btn.textContent='基准 '+k.frame;btn.title+=' · 待机基础姿势'
   }
   btn.dataset.frame=k.frame;btn.onclick=()=>jump(k.frame);list.append(btn);
   const marker=btn.cloneNode(false);
   marker.onclick=btn.onclick;marker.style.left=(k.frame-1)*100/(clip.frames-1)+'%';timeline.append(marker)
  }
  const index=$('myActions');index.length=1;
  for(const [id,a] of Object.entries(motions)){
    const opt=new Option(a.heroName+' · '+a.actionName+'  ('+a.keys.length+' 帧'+(Object.keys(a.locks||{}).length?' · 固定':'')+')',id);
    index.add(opt);
  }
  index.value=motions[motionId]?motionId:'';
  [...$('clips').children].forEach((b,j)=>b.classList.toggle('saved',!!motions[key+'/'+data.clips[j].id]));
  $('undo').disabled=!steps().undo.length;$('redo').disabled=!steps().redo.length;
  $('pastePose').disabled=clipboard?.key!==key;
  $('compare').disabled=!hasPose();
  stage.classList.toggle('edited',hasPose());
  lastFrame=-1;syncFrame()
 }
 function syncFrame(){
  const frame=fnum();if(lastFrame===frame)return;lastFrame=frame;
  for(const e of document.querySelectorAll('#posesList button,#poseTrack button'))e.classList.toggle('on',+e.dataset.frame===frame);
  $('delPose').disabled=!poseAt();
  tag('editStatus',notSaved?'需导出':poseAt()?'第 '+frame+' 帧 · 已存':'第 '+frame+' 帧');
  if(active&&!playing&&!action)syncSliders()
 }
 function selectClip(){
  motionId=key+'/'+clip.id;
  if(!steps())history.set(motionId,{undo:[],redo:[]});
  if(active)play(false);
  rebuild();compare(false);setupJointList();listKeys();
 }
 // Some art assets pivot the body at the top of the original texture area.
 // Give the user a handle in the actual torso, with compensating translation.
 function handle(b){
  const offset=b.userData.handle;
  return offset?offset.clone().applyMatrix4(b.matrixWorld):v().setFromMatrixPosition(b.matrixWorld)
 }
 function holdPivot(b,before,after){
   const p=b.userData.handle;if(!p)return v();
   const arm=p.clone().multiply(b.scale);
   return arm.clone().applyQuaternion(before).sub(arm.applyQuaternion(after))
 }
 function setupJointList(){
  for(const b of bones){
    if(!/^(m_)?body$/.test(b.name)||b.parent.name==='chest')continue;
    const bounds=new T.Box3();
    for(const child of b.children)if(child.isMesh){
      if(!child.geometry.boundingBox)child.geometry.computeBoundingBox();
      bounds.union(child.geometry.boundingBox)
    }
    if(bounds.isEmpty())for(const child of b.children)bounds.expandByPoint(child.position);
    if(!bounds.isEmpty()&&bounds.getCenter(v()).length()>4)b.userData.handle=bounds.getCenter(v())
  }
  const sel=$('joint');sel.replaceChildren();
  visible=bones.filter(b=>bonePriority(b.name,key)===2);
  for(const [level,title] of [[2,'主要关节'],[1,'装备与次级关节'],[0,'模型细节']]){
   const group=document.createElement('optgroup');group.label=title;
   for(const b of bones)if(bonePriority(b.name,key)===level)group.append(new Option(label(b.name),b.name));
   if(group.children.length)sel.append(group)
  }
  if(!nodes[selected])selected=nodes.right_hand?'right_hand':nodes.head?'head':nodes.body?'body':(visible[1]||bones[0]).name;
  hover='';sel.value=selected;syncSliders()
 }
 function choose(name){
   if(!nodes[name])return;
   selected=name;$('joint').value=name;syncSliders();updateLockBar();dirty=true
 }
 function setMode(value){
  mode=value;
  tag('editHelp',({auto:'拖手脚带动四肢。拖空白或按住右键转动视角，滚轮缩放。',turn:'拖关节点转动，拖金色圆环扭转。下方三轴可微调角度。',shift:'在画面内拖动可移动骨骼。切到侧面可调整纵深，数值单位为模型像素。'})[mode]);
  for(const btn of $('editModes').children)btn.classList.toggle('on',btn.dataset.mode===mode);
  if(clip){syncSliders();updateLockBar()}dirty=true
 }
 function toggle(force=!active){
   if(!clip)return;
   finish();if(cycling)$('cycle').click();
   if(original)compare(false);
   active=force;handles=true;
   $('editPanel').hidden=!active;aside.classList.toggle('editing',active);aside.classList.remove('show');
   aside.scrollTop=0;stage.classList.toggle('working',active);
   $('edit').setAttribute('aria-pressed',String(active));
   $('edit').querySelector('span').textContent=active?'完成编辑':'摆姿势';
   tag('bones',active?'隐藏关节':showBones?'隐藏骨骼':'显示骨骼');
   $('bones').classList.toggle('on',active||showBones);
   tag('hint',active?'拖关节摆姿势　·　右键转视角':'拖动旋转　·　滚轮缩放');
   if(active){
    jump(fnum());setMode('auto');listKeys();
    if(matchMedia('(max-width:710px)').matches)toast('点击英雄名展开编辑工具')
   }
   surface.style.cursor='grab';dirty=true;
 }
 function toggleHandles(){
  handles=!handles;tag('bones',handles?'隐藏关节':'显示关节');$('bones').classList.toggle('on',handles);dirty=true
 }
 function syncSliders(){
  if(!joint()||!clip)return;
  let d=(draft||corrections(fnum()))[selected]||identity;
  const locked=locks[selected];
  if(locked&&!original){
   // Show the captured adjustment, even when another frame is selected.
   const a=locked.transform,tr=clip.tracks[selected];
   const ref=tr?.[tr.length===1?0:locked.frame-1]||identity;
   const rotation=q().fromArray(ref,3).normalize().invert().multiply(q().fromArray(a,3).normalize());
   d=[a[0]-ref[0],a[1]-ref[1],a[2]-ref[2],...rotation.toArray()]
  }
  const moving=mode==='shift',e=new T.Euler().setFromQuaternion(q().fromArray(d,3).normalize(),'ZYX');
  const values=moving?d.slice(0,3):[e.x/rad,e.y/rad,e.z/rad];
  sliders.forEach(([r,n],i)=>{
   const max=moving?64:180;const val=+values[i].toFixed(2);
   for(const item of [r,n]){
     item.min=-max;item.max=max;item.step=moving?.05:.5;
     item.title=(moving?'局部位移（模型像素）':'局部旋转（度）')+' · '+ 'XYZ'[i];
     if(document.activeElement!==item)item.value=val
   }
  });
 }
 function axisInput(i,value){
  if(locks[selected]||!Number.isFinite(value)||!beginEdit())return;
  if(!action){
    draft=copy(corrections(fnum()));
    action={axis:true,changed:false,previous:(draft[selected]||identity).slice()};
  }
  if(!action.axis)return;
  const a=action.previous.slice();
  if(mode==='shift')a[i]=T.MathUtils.clamp(value,-64,64);
  else{
   const e=new T.Euler().setFromQuaternion(q().fromArray(a,3).normalize(),'ZYX');
   e['xyz'[i]]=T.MathUtils.clamp(value,-180,180)*rad;
   q().setFromEuler(e).toArray(a,3);
   if(joint().userData.handle){
    const beforeQ=q().fromArray(action.previous,3).normalize();
    const nextQ=q().fromArray(a,3).normalize();
    const track=clip.tracks[selected],base=joint().bind.clone();
    if(track)base.multiply(q().fromArray(track[track.length===1?0:fnum()-1],3).normalize());
    const d=holdPivot(joint(),beforeQ.premultiply(base),nextQ.premultiply(base));
    a[0]+=d.x;a[1]+=d.y;a[2]+=d.z
   }
  }
  draft[selected]=a;action.changed=true;dirty=true
 }
 for(const [i,c] of ['#f89d91','#91e1b8','#87c3ff'].entries()){
  const el=document.createElement('div');el.className='axis';
  const x='XYZ'[i];el.style.setProperty('--c',c);
  el.innerHTML='<label style="color:var(--c)" for="range'+x+'">'+x+'</label><input type="range" id="range'+x+'"><input type="number" aria-label="'+x+' 轴数值">';
  const [r,n]=el.querySelectorAll('input');
  r.oninput=()=>{axisInput(i,r.valueAsNumber);n.value=r.value};
  n.onchange=()=>{axisInput(i,n.valueAsNumber);finish();n.blur()};
  r.onchange=()=>{finish();r.blur()};
  n.onkeydown=e=>{if(e.key==='Enter')n.blur()};
  sliders.push([r,n]);$('axisList').append(el)
 }
 $('joint').onchange=e=>{choose(e.target.value);e.target.blur()};
 [...$('editModes').children].forEach(b=>b.onclick=()=>setMode(b.dataset.mode));
 $('edit').onclick=()=>toggle();$('doneEdit').onclick=()=>toggle(false);
 $('undo').onclick=()=>historyStep(true);$('redo').onclick=()=>historyStep(false);
 $('compare').onclick=()=>compare(!original);
 $('savePose').onclick=()=>{beginEdit();record(corrections(fnum()));if(!notSaved)toast('已保存第 '+fnum()+' 帧')};
 $('delPose').onclick=()=>{beginEdit();commit(keys.filter(k=>k.frame!==fnum()))};
 $('resetBone').onclick=()=>{
   beginEdit();const x=copy(corrections(fnum()));const chain=mode==='auto'?poseIKChain(joint()):null;
   for(const b of chain||[joint()])if(!locks[b.name])delete x[b.name];
   record(x);syncSliders()
 };
 $('myActions').onchange=async e=>{
   const row=motions[e.target.value];e.target.blur();if(!row)return;
   const ix=(await readHero(row.hero)).clips.findIndex(c=>c.id===row.action);
   if(ix<0){toast('未找到对应动作',true);return}
   await load(row.hero,ix);
   if(row.hero===key&&which===ix){
    const saved=row.keys.find(k=>k.idleBase)||row.keys[0]||Object.values(row.locks)[0];jump(saved.frame);
    if(saved.selected)choose(saved.selected)
   }
 };
 $('duplicate').onclick=()=>{
  beginEdit();render();
  clipboard={key,frame:fnum(),bones:bones.map(b=>[b.name,b.position.clone(),b.quaternion.clone()])};
  $('pastePose').disabled=false;toast('已复制完整姿势，切到目标帧即可粘贴')
 };
 $('pastePose').onclick=()=>{
  if(clipboard?.key!==key)return;beginEdit();apply(clip,t);
  const result={};
  for(const [n,pos,rot] of clipboard.bones){
    const b=nodes[n];
    if(locks[n]){
      const current=corrections(fnum())[n];
      if(current)result[n]=current;
      continue
    }
    result[n]=[...pos.clone().sub(b.position).toArray(),...b.quaternion.clone().invert().multiply(rot).toArray()]
  }
  record(result);if(!notSaved)toast('已粘贴并保存第 '+fnum()+' 帧')
 };

 // Screen-space overlays use CSS pixels even on high DPI displays.
 function project(p){
  const k=p.clone().project(cam);
  return {x:(1+k.x)*canvas.clientWidth*.5,y:(1-k.y)*canvas.clientHeight*.5,z:k.z}
 }
 function draw(){
  syncFrame();
  canvas.hidden=!active||playing||original||!handles;
  if(canvas.hidden)return;
  const W=stage.clientWidth,H=stage.clientHeight,ratio=Math.min(devicePixelRatio,1.5);
  const ww=Math.round(W*ratio),hh=Math.round(H*ratio);
  if(canvas.width!==ww||canvas.height!==hh){canvas.width=ww;canvas.height=hh}
  ctx.setTransform(ratio,0,0,ratio,0,0);ctx.clearRect(0,0,W,H);
  positions.clear();
  const points=visible.includes(joint())?visible:visible.concat(joint());
  for(const b of points)positions.set(b.name,project(handle(b)));
  ctx.lineCap='round';
  for(const b of points){
    const p=positions.get(b.name);let par=b.parent;
    if(p.z< -1||p.z>1)continue;
    while(par&&par!==player&&!positions.has(par.name))par=par.parent;
    if(!par||par===player)continue;
    const a=positions.get(par.name);
    ctx.beginPath();ctx.moveTo(a.x,a.y);ctx.lineTo(p.x,p.y);
    ctx.strokeStyle='#061424a1';ctx.lineWidth=3;ctx.stroke();
    ctx.strokeStyle=b.name===selected||par.name===selected?'#ffdb86':'#8ef5dfb3';ctx.lineWidth=1.4;ctx.stroke()
  }
  function circle(p,r,fill,border,width=1.6){
    ctx.beginPath();ctx.arc(p.x,p.y,r,0,2*pi);
    if(fill){ctx.fillStyle=fill;ctx.fill()}
    ctx.strokeStyle=border;ctx.lineWidth=width;ctx.stroke()
  }
  for(const b of points){
    const p=positions.get(b.name);if(p.z< -1||p.z>1)continue;
    const end=!!poseIKChain(b);
    if(locks[b.name])circle(p,6.4,'#fac276','#73481a',2);
    else circle(p,end?6:4.4,end?'#b6fff2':'#163841',end?'#113835':'#9eeedf');
  }
  const chosen=positions.get(selected);
  if(chosen){
    circle(chosen,9,'#312a17','#f7d393',2);circle(chosen,3.4,'#ffdf98','#ffe7b7');
    if(mode==='turn')circle(chosen,42,null,'#f3cb8fc2',2);
  }
  const current=hover&&positions.has(hover)?hover:selected;
  const p=positions.get(current);
  if(p){
    if(current!==selected)circle(p,8,null,'#fff');
    const text=label(current)+(locks[current]?' · 已固定':mode==='auto'&&poseIKChain(nodes[current])?' · 联动':'');
    ctx.font='12px "Microsoft YaHei UI",sans-serif';
    const w=ctx.measureText(text).width+17;
    const x=Math.max(4,Math.min(W-w-4,p.x+14)),y=Math.max(25,Math.min(H-15,p.y-(mode==="turn"?53:13)));
    ctx.fillStyle='#081b2bec';ctx.beginPath();ctx.roundRect(x,y-19,w,25,5);ctx.fill();
    ctx.fillStyle=current===selected?'#ffe3ac':'#bef8ef';ctx.fillText(text,x+8,y-2);
  }
 }
 function localPos(e){
  const r=surface.getBoundingClientRect();return {x:e.clientX-r.left,y:e.clientY-r.top,w:r.width,h:r.height}
 }
 function pick(p,mesh){
   if(handles&&!original){
    let best='',d=13.5;
    for(const [name,a] of positions){
     const s=Math.hypot(a.x-p.x,a.y-p.y);
     if(a.z>1||a.z< -1||s>d)continue;
     if(best&&Math.abs(s-d)<.5){
       // In assisted mode prefer a reachable wrist over the weapon sharing
       // its pivot. Rotation and move modes prioritize the explicit choice.
       const end=mode==='auto'&&poseIKChain(nodes[best]);
       if(end||best===selected&&!(mode==='auto'&&poseIKChain(nodes[name])))continue
     }
     d=s;best=name
    }
    if(best)return best;
    const focus=positions.get(selected);
    if(mode==='turn'&&focus&&Math.abs(Math.hypot(p.x-focus.x,p.y-focus.y)-42)<8)return selected
   }
   if(!mesh)return '';
   hitTest.setFromCamera({x:p.x/p.w*2-1,y:1-p.y/p.h*2},cam);
   const hit=hitTest.intersectObject(player,true).find(h=>h.object.parent.visible&&
     (!h.object.parent.name.startsWith('fx_')||h.object.parent.name===selected));
   if(!hit)return '';
   let b=hit.object.parent;
   if(b.name===selected)return b.name;
   while(b.parent!==player&&bonePriority(b.name,key)===0)b=b.parent;
   if(/^(bow_|arrow)/.test(b.name)&&nodes.weapon)b=nodes.weapon;
   return b.name
 }
 function down(e){
   if(!active||e.button!==0||e.altKey||original)return false;
   if(playing){jump(fnum());render()}
   const p=localPos(e),name=pick(p,true);if(!name)return false;
   choose(name);beginEdit();
   const b=joint(),chain=mode==='auto'?poseIKChain(b):null;
   const origin=handle(b);
   const center=project(origin),d=Math.hypot(p.x-center.x,p.y-center.y);
   let kind=mode;
   if(kind==='auto')kind=chain?'ik':name==='root'||name==='hips'?'shift':'turn';
   if(e.shiftKey)kind='shift';
   const affected=kind==='ik'?chain.slice(0,2):[b];
   const blocked=affected.find(x=>locks[x.name]);
   if(blocked){toast(label(blocked.name)+'已固定，可在组合管理中解锁');return true}
   draft=copy(corrections(fnum()));
   bases=affected.map(x=>{
    const delta=draft[x.name]||identity;
    const start=x.quaternion.clone().normalize(),pos=x.position.clone();
    const base=start.clone().multiply(q().fromArray(delta,3).normalize().invert());
    return {x,start,pos,inv:base.invert(),basePos:pos.clone().sub(v(...delta.slice(0,3)))}
   });
   const flat=cam.getWorldDirection(v()).normalize();
   const ndc=origin.clone().project(cam);
   const pivot=b.parent.getWorldQuaternion(q()).normalize();
   action={p,kind,chain,b,origin,center,ndc,pivot,flat,changed:false,
     roll:mode==='turn'&&Math.abs(d-42)<9,
     anchor:Math.atan2(p.y-center.y,p.x-center.x)};
   hover=name;surface.style.cursor='grabbing';dirty=true;return true
 }
 function move(e){
   if(!active||playing||original)return;
   const p=localPos(e);
   if(!action){
     const picked=pick(p,false);
     if(hover!==picked){hover=picked;surface.style.cursor=hover?'move':'grab';dirty=true}
     return
   }
   if(action.axis)return;
   const a=action,dx=p.x-a.p.x,dy=p.y-a.p.y;
   if(!a.changed&&Math.hypot(dx,dy)<2)return;
   a.changed=true;
   const target=a.ndc.clone();target.x+=dx*2/a.p.w;target.y-=dy*2/a.p.h;target.unproject(cam);
   for(const {x,start,pos} of bases){x.quaternion.copy(start);x.position.copy(pos)}
   if(a.kind==='shift'){
     a.b.position.add(a.b.parent.worldToLocal(target).sub(a.b.parent.worldToLocal(a.origin.clone())))
   }else if(a.kind==='ik'){
     if(!poseIK(a.chain,target,cam))return
   }else{
     let rot=q();
     if(a.roll){
       const angle=Math.atan2(p.y-a.center.y,p.x-a.center.x)-a.anchor;
       rot.setFromAxisAngle(a.flat,angle)
     }else{
       const axis=v(dy,dx,0).applyQuaternion(cam.quaternion).normalize();
       if(axis.lengthSq()>.5)rot.setFromAxisAngle(axis,Math.hypot(dx,dy)*pi/310)
     }
     a.b.quaternion.premultiply(a.pivot.clone().invert().multiply(rot).multiply(a.pivot)).normalize();
     a.b.position.add(holdPivot(a.b,bases[0].start,a.b.quaternion))
   }
   for(const {x,inv,basePos} of bases){
    draft[x.name]=[...x.position.clone().sub(basePos).toArray(),
       ...inv.clone().multiply(x.quaternion).normalize().toArray()]
   }
   syncSliders();dirty=true
 }
 function finish(cancel=false){
   if(!action)return;
   const savePose=action.changed&&!cancel,done=draft;
   draft=null;bases=null;action=null;surface.style.cursor='grab';
   if(savePose)record(done);
   lastFrame=-1;dirty=true
 }
 function leave(){if(!action&&hover){hover='';dirty=true}}
 function shortcut(e){
  if(e.key==='Escape'){
   $('fileMenu').hidden=true;
   if(action)finish(true);else if(original)compare(false);else if(active)toggle(false);
   return true
  }
  if(e.ctrlKey||e.metaKey){
    if(!active)return false;
    if(e.code==='KeyZ'||e.code==='KeyY'){historyStep(e.code==='KeyZ'&&!e.shiftKey);return true}
    if(e.code==='KeyS'){$('savePose').click();return true}
    return false
  }
  if(!e.altKey&&e.code==='KeyP'){if(!e.repeat)toggle();return true}
  if(action)return true;
  if(active&&!e.altKey&&e.code==='KeyK'){$('savePose').click();return true}
  return false
 }

 // Export only edits and their source IDs, never meshes or a browser profile.
 function download(){
   finish();
   const item={format,version:1,...(solo?{studio:studioEdition}:{}),createdAt:new Date().toISOString(),notes,motions};
   const a=document.createElement('a');a.download=solo?studioName+'-动作与批注.json':'MobArena-姿势与批注.json';
   a.href=URL.createObjectURL(new Blob([JSON.stringify(item,null,2)],{type:'application/json'}));
   a.click();setTimeout(()=>URL.revokeObjectURL(a.href),5000);
   toast('导出 '+totalText()+'、'+Object.keys(notes).length+' 条文字批注')
 }
 const isMap=o=>o&&typeof o==='object'&&!Array.isArray(o);
 function assert(ok){if(!ok)throw new Error('无法识别此文件或动作版本不匹配')}
 async function restore(file){
   if(!file)return;
   assert(file.size<=30*1024*1024);
   const obj=JSON.parse(await file.text());
   assert(isMap(obj));
   const full=obj.format===format,rows=full?obj.motions:{},comments=full?obj.notes:obj;
   assert(isMap(rows)&&isMap(comments));
   if(full)assert(solo?obj.studio===studioEdition:!obj.studio);
   const ids=new Set([...Object.keys(rows),...Object.keys(comments)]);
   if(!ids.size){toast('文件里还没有可导入的姿势或批注');return}
   const safe={},incoming={};let skipped=0,added=0,lockImports=0;
   for(const id of ids){
     const [hero,act]=id.split('/');
     assert(Object.hasOwn(CATALOG,hero)&&id===hero+'/'+act);
     const src=await readHero(hero),c=src.clips.find(a=>a.id===act);
     assert(c);
     const valid=f=>Number.isInteger(f)&&f>=1&&f<=c.frames;
     if(Object.hasOwn(rows,id)){
       const r=rows[id];
       assert(r?.hero===hero&&r.action===act&&r.frames===c.frames&&r.skillId===c.skillId&&r.fps===c.fps);
       assert(Array.isArray(r.keys)&&r.keys.length<=r.frames);
       const importedLocks=r.locks??{};
       assert(isMap(importedLocks)&&(r.keys.length||Object.keys(importedLocks).length));
       const combinedLocks={};
       for(const [name,info] of Object.entries(importedLocks)){
         const x=info?.transform;
         assert(Object.hasOwn(src.bones,name)&&valid(info.frame)&&Array.isArray(x)&&x.length===7&&x.every(Number.isFinite));
         assert(Math.abs(Math.hypot(...x.slice(3))-1)<.001&&x.slice(0,3).every(a=>Math.abs(a)<1e5));
         if(motions[id]?.locks?.[name])skipped++;
         else combinedLocks[name]={frame:info.frame,transform:x}
       }
       const newLocks=Object.keys(combinedLocks).length;
       lockImports+=newLocks;
       Object.assign(combinedLocks,motions[id]?.locks||{});
       const all=new Map();
       const baseCount=r.keys.filter(k=>k?.idleBase===true).length;
       assert(!baseCount||(act==='idle'&&baseCount===1&&r.keys.filter(k=>endpoint(k,c.frames)).length<2));
       for(const k of r.keys){
         assert(valid(k?.frame)&&!all.has(k.frame)&&isMap(k.bones));
         assert(!Object.hasOwn(k,'idleBase')||typeof k.idleBase==='boolean');
         for(const [name,d] of Object.entries(k.bones)){
           assert(Object.hasOwn(src.bones,name)&&Array.isArray(d)&&d.length===7&&d.every(Number.isFinite));
           assert(Math.abs(Math.hypot(...d.slice(3))-1)<.001&&d.slice(0,3).every(x=>Math.abs(x)<1e5))
         }
         const entry={frame:k.frame,bones:k.bones,selected:Object.hasOwn(src.bones,k.selected)?k.selected:''};
         if(k.idleBase===true)entry.idleBase=true;
         all.set(k.frame,entry)
       }
       for(const k of motions[id]?.keys||[]){
         if(all.has(k.frame))skipped++;
         all.set(k.frame,k)
       }
       // Conflicting imports cannot silently change the local loop or its seam.
       const merged=[...all.values()],combined=merged.filter(k=>k.idleBase);
       if(combined.length>1||(combined.length&&merged.filter(k=>endpoint(k,c.frames)).length>1))
         throw new Error('idle-conflict');
       added+=all.size-(motions[id]?.keys.length||0);
       safe[id]={hero,heroName:src.name,action:act,actionName:c.name,frames:c.frames,fps:c.fps,skillId:c.skillId,
          locks:combinedLocks,keys:Array.from(all.values()).sort((a,b)=>a.frame-b.frame)}
     }
     if(Object.hasOwn(comments,id)){
       const n=comments[id];
       assert(valid(n?.frame)&&typeof n.comment==='string'&&Number.isFinite(n.yaw)&&Number.isFinite(n.pitch));
       if(notes[id])skipped++;
       else incoming[id]={hero:src.name,action:c.name,frame:n.frame,yaw:n.yaw,pitch:n.pitch,zoom:Number.isFinite(n.zoom)?T.MathUtils.clamp(n.zoom,.36,1.95):1,comment:n.comment}
     }
   }
   finish();Object.assign(motions,safe);Object.assign(notes,incoming);
   save();history.clear();selectClip();refresh();dirty=true;
   try{localStorage.setItem(noteStore,JSON.stringify(notes))}catch{notSaved=true}
   toast('导入 '+added+' 帧、'+lockImports+' 处固定和 '+Object.keys(incoming).length+' 条批注'+(skipped?'，保留已有 '+skipped+' 项':'')+(notSaved?'，存储不足请另行导出':''),notSaved);
 }
 $('transfer').onclick=()=>{
   $('fileMenu').hidden=!$('fileMenu').hidden;
   $('transfer').setAttribute('aria-expanded',String(!$('fileMenu').hidden))
 };
 document.addEventListener('click',e=>{
   if(!e.target.closest('#transfer')){$('fileMenu').hidden=true;$('transfer').setAttribute('aria-expanded','false')}
 });
 $('sharePose').onclick=$('bundle').onclick=download;
 $('importBtn').onclick=()=>$('importFile').click();
 $('importFile').onchange=async e=>{
   const f=e.target.files[0];e.target.value='';
   try{await restore(f)}catch(err){
    toast(err.message==='idle-conflict'?'待机基础姿势或首尾帧有冲突，未导入。请先导出本地记录。':'未导入，请选择本审阅室导出的动作或文字批注 JSON。',true)
   }
 };
 window.addEventListener('storage',e=>{
  if(!clip||!e.newValue)return;
  if(e.key===storage&&!notSaved){
    motions=JSON.parse(e.newValue);history.clear();history.set(motionId,{undo:[],redo:[]});
    rebuild();listKeys();refresh();dirty=true
  }else if(e.key===noteStore){
    notes=JSON.parse(e.newValue);refresh()
  }
 });
 window.addEventListener('beforeunload',e=>{
   if(notSaved||notesPending||action?.changed){e.preventDefault();e.returnValue=''}
 });
 window.addEventListener('blur',()=>finish());
 return {noteFailure(){notesPending=true;toast('浏览器未能保存批注，请导出动作和批注。',true)},get active(){return active},draw,apply:pose,down,move,leave,finish,selectClip,toggleHandles,shortcut,
   hasPoseFor(id){return !!motions[id]},
   hasMarks(id){return [...Object.keys(notes),...Object.keys(motions)].some(k=>k.startsWith(id+'/')||k.startsWith(id+'_grounded/'))}
 };
})();
