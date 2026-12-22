// Batch 2 single-hero studio controller (works for all 24 Batch 2 heroes, including dual-form Ender Dragon).
const studio=(()=>{
 const aside=document.querySelector('aside'),list=$('list'),nav=$('batches');
 const narrow=matchMedia('(max-width:710px)');
 const pad=n=>String(n).padStart(2,'0');
 const meta=typeof STUDIO_META==='object'&&STUDIO_META?STUDIO_META:{};
 function currentMeta(){return meta[key]||meta[studioHero]||{}}
 function sequenceFor(){return currentMeta().sequence||[]}
 function rank(i){
   const seq=sequenceFor();
   if(!seq.length)return i;
   const n=seq.indexOf(data.clips[i].id);
   return n<0?seq.length+i:n;
 }
 function cameraGroup(c){
   const groups=currentMeta().cameraGroups||[];
   for(const grp of groups){
     if(grp.includes(c.id))return data.clips.filter(a=>grp.includes(a.id));
   }
   return null;
 }
 let rows=[],order=[],source=null,marks=[],repeat=false,repeatOverride=null;
 const element=(name,cls,text)=>{
   const el=document.createElement(name);
   if(cls)el.className=cls;
   if(text!=null)el.textContent=text;
   return el;
 };
 const button=(id,label,title,click)=>{
   const b=element('button','',label);b.id=id;b.title=title;b.onclick=click;return b;
 };
 document.body.classList.add('solo');
 document.title=studioName+' · 动作审阅室 | MobArena 第二批';
 const initMeta=currentMeta();
 if(initMeta.noteHint)$('note').placeholder=initMeta.noteHint;
 if(initMeta.jointHint)$('findJoint').placeholder=initMeta.jointHint;
 aside.querySelector('.row span').textContent='动作库';
 $('doneEdit').textContent='返回动作库 ‹';
 $('doneEdit').addEventListener('click',()=>{if(narrow.matches)aside.classList.add('show')});
 $('importBtn').textContent='导入本版动作或批注…';

 // Dual-form Ender Dragon switcher stays safely inside clip bounds
 if(studioHero==='ender_dragon'){
   $('dragon').onclick=()=>{
     const target=key==='ender_dragon'?'ender_dragon_grounded':'ender_dragon';
     const nextIdx=which<7?which:0;
     load(target,nextIdx);
   };
   if(typeof SKELETON_BLEND_GROUNDED==='string'&&SKELETON_BLEND_GROUNDED){
     const dl=element('button','','下载栖落态原始骨架与动作 · Blender');
     dl.id='getModelGrounded';
     dl.title='下载末影龙栖落态完整 Blender 骨骼与动作工程。';
     dl.onclick=()=>{
       const bytes=Uint8Array.from(atob(SKELETON_BLEND_GROUNDED),c=>c.charCodeAt(0));
       const a=element('a');
       a.download='末影龙-栖落.blend';
       a.href=URL.createObjectURL(new Blob([bytes],{type:'application/octet-stream'}));
       a.click();
       setTimeout(()=>URL.revokeObjectURL(a.href),30000);
     };
     $('fileMenu').append(dl);
   }
 }

 const loop=button('repeat','','',()=>{
   if(!clip)return;
   if(cycling)$('cycle').click();
   repeatOverride=!repeat;syncMode();
   if(t>=1)play(true);
 });
 $('rates').before(loop);
 const track=element('div');track.id='beats';$('timeline').append(track);
 const cycle=$('cycle');
 cycle.title='从本段开始按列表顺序播放，每个动作一次（L）';
 cycle.onclick=()=>{
   if(!clip)return;
   if(editor.active)$('doneEdit').click();
   cycling=!cycling;syncMode();
   if(cycling){t=0;play(true);aside.classList.remove('show')}
 };
 nav.setAttribute('aria-label','切换动作');
 nav.replaceChildren(
  button('previousState','上一段','上一个动作（↑）',()=>advance(-1)),
  cycle,
  button('nextState','下一段','下一个动作（↓）',()=>advance(1))
 );
 const library=button('library','动作库','打开动作库',()=>{
   if(editor.active){$('doneEdit').click();return}
   aside.classList.toggle('show');reveal();
 });
 nav.prepend(library);
 const hints=element('div','libraryKeys');
 hints.innerHTML='<span><kbd>↑</kbd><kbd>↓</kbd> 换动作</span><span><kbd>←</kbd><kbd>→</kbd> 逐帧</span>';
 list.after(hints);
 const nowPlaying=element('span','songIcon');
 nowPlaying.innerHTML='<svg width="15" height="15" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"><path d="M2 6v4M6 3v10M10 4v8M14 7v2"/></svg>';
 new MutationObserver(()=>{if(!editor.active)reveal()}).observe(aside,{attributes:true,attributeFilter:['class']});

 function syncMode(){
   repeat=repeatOverride??(clip.loop!==false||['attack','attack2','crit'].includes(clip.id));
   loop.textContent=repeat?'循环':'单次';
   loop.title=repeat?'切换为单次播放（R）':'切换为循环播放（R）';
   loop.setAttribute('aria-pressed',String(repeat));loop.hidden=cycling;
   cycle.classList.toggle('on',cycling);
   cycle.textContent=cycling?'停止连播':'全部连播';
   cycle.setAttribute('aria-pressed',String(cycling));
 }
 function open(i){
   if(!clip)return;
   select(i);play(!editor.active);aside.classList.remove('show');
 }
 function advance(by){
   if(!clip||!order.length)return;
   open(order[(order.indexOf(which)+by+order.length)%order.length]);
 }
 function makeList(){
   rows=[];order=[];list.replaceChildren();source=data;
   $('count').textContent=data.clips.length+' 段';
   const sections=new Map();
   const indices=data.clips.map((_,i)=>i);
   indices.sort((a,b)=>rank(a)-rank(b));
   for(const i of indices){
     const group=data.clips[i].group||'基础';
     if(!sections.has(group))sections.set(group,[]);
     sections.get(group).push(i);
   }
   for(const [name,items] of sections){
     const title=element('h3','',name);title.append(element('small','',pad(items.length)));list.append(title);
     for(const i of items){
       const c=data.clips[i],duration=((c.frames-1)/c.fps).toFixed(2);
       const el=button('state-'+c.id,'',c.cue||c.name,()=>open(i));
       el.dataset.id=c.id;
       el.append(element('small','sequence',pad(order.length+1)),element('span','clipTitle',c.name),
         element('span','savedGem'),element('small','clipDuration',duration+'s'));
       list.append(el);order.push(i);rows[i]=el;
     }
   }
 }
 function reveal(){
   if(editor.active||!rows[which]||!list.clientHeight)return;
   const active=rows[which],a=active.getBoundingClientRect(),bounds=list.getBoundingClientRect();
   if(a.top<bounds.top||a.bottom>bounds.bottom)list.scrollTop+=(a.top+a.bottom-bounds.top-bounds.bottom)/2;
 }
 function refresh(){
   if(source!==data)makeList();
   rows.forEach((el,i)=>{
     const id=key+'/'+data.clips[i].id,chosen=i===which;
     el.classList.toggle('on',chosen);el.setAttribute('aria-current',String(chosen));
     const dot=el.querySelector('.savedGem'),edited=editor.hasPoseFor(id),commented=!!notes[id];
     dot.classList.toggle('edited',edited);dot.classList.toggle('noted',commented);
     dot.title=edited&&commented?'已调整并批注':edited?'已调整姿势':commented?'已批注':'';
   });
   if(rows[which])rows[which].prepend(nowPlaying);
   reveal();
 }
 function selectState(){
   syncMode();
   const m=currentMeta();
   $('kicker').textContent=(m.kicker||styles[CATALOG[key].style]||'第二批')+'  /  '+(clip.group||'动作');
   $('actionName').textContent=clip.name;
   if(which>=7&&clip.effect){
     const slot=data.clips.slice(3,7).findIndex(c=>c.skillId===clip.skillId);
     if(slot>=0)$('clips').children[slot+3]?.classList.add('on');
   }
   $('role').textContent=clip.cue||'';
   $('role').hidden=!clip.cue||(which>=7&&!clip.effect);
   marks=(clip.marks||[]).filter(m=>m.frame>=1&&m.frame<=clip.frames).sort((a,b)=>a.frame-b.frame);
   track.replaceChildren();delete track.dataset.current;
   for(const {frame,label} of marks){
     const at=(frame-1)/(clip.frames-1);
     const el=button('beat-'+frame,'',label+' · 第 '+frame+' 帧',()=>seek(at));
     el.style.left=(at*100)+'%';el.setAttribute('aria-label',el.title);
     if(frame===clip.contact+1)el.className='peakBeat';
     track.append(el);
   }
 }
 function phase(f){
   const at=marks.findLastIndex(m=>m.frame<=f+1);
   const fallback=clip.contact<0?clip.group||clip.name:f<clip.contact-1?'蓄势':f<=clip.contact+1?'发力':'收势';
   const text=at<0?fallback:marks[at].label;
   if($('hudtxt').textContent!==text)$('hudtxt').textContent=text;
   if(track.dataset.current!==String(at)){
     track.dataset.current=at;
     Array.from(track.children).forEach((e,i)=>e.classList.toggle('current',i===at));
   }
 }
 let transition;
 function captureState(i,reset){
   transition=null;
   if(reset||editor.active||!clip||i===which)return;
   const next=data.clips[i];
   if(!next||next.id==='respawn'||clip.id==='death'||(clip.id==='respawn'&&t<.82))return;
   const chains=currentMeta().chains||[];
   for(const chain of chains){
     const a=chain.indexOf(clip.id);
     if(a>=0&&chain[a+1]===next.id)return;
   }
   transition={elapsed:0,duration:.145,oldCam:cam.position.clone(),oldRotation:cam.quaternion.clone(),
     bones:bones.map(b=>[b,b.position.clone(),b.quaternion.clone(),b.scale.clone()])};
 }
 function mixState(){
   if(!transition)return;
   let x=Math.min(1,transition.elapsed/transition.duration);
   setCam();
   if(x>=1){transition=null;return}
   const old=1-x*x*(3-2*x);
   for(const [b,pos,rot,size] of transition.bones){
     if(projectile.test(b.name))continue;
     b.position.lerp(pos,old);b.quaternion.slerp(rot,old);b.scale.lerp(size,old);
   }
   cam.position.lerp(transition.oldCam,old);
   cam.quaternion.slerp(transition.oldRotation,old);
   player.updateMatrixWorld(true);
 }
 function stopMix(){if(transition){transition=null;setCam()}}
 function tick(u,dt){
   if(transition){transition.elapsed+=dt;return}
   if(u<1)t=u;
   else if(cycling)advance(1);
   else if(repeat)t=u%1;
   else{t=1;play(false)}
 }
 function shortcut(e){
   if(e.code==='ArrowUp'||e.code==='ArrowDown')advance(e.code==='ArrowUp'?-1:1);
   else if(e.code==='KeyR'){if(!e.repeat)loop.click()}
   else if(e.code==='KeyL'){if(!e.repeat)cycle.click()}
   else if(e.key==='Escape'&&aside.classList.contains('show'))aside.classList.remove('show');
   else return false;
   return true;
 }
 return {selectState,refresh,phase,tick,shortcut,captureState,mixState,stopMix,cameraGroup};
})();
