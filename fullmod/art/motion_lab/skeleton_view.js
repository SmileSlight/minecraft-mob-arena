// Optional single-hero controls. The general roster does not package this module.
const studio=(()=>{
 const aside=document.querySelector('aside'),list=$('list'),nav=$('batches');
 const narrow=matchMedia('(max-width:710px)');
 const pad=n=>String(n).padStart(2,'0');
 // The first seven clips keep their I / M / A / 1–4 bindings. The library
 // and continuous playback use this separate, per-hero viewing order.
 const gunner=studioHero==='pillager';
 const salute=['r','deploy','aim','track','fire','finale','stow','cancel','to_run'];
 const sequence=gunner?[
   'idle','ready','inspect','walk','move','sprint','strafe_l','strafe_r',
   'attack','hip','last','reload','barrage','q','w','e','slide_attack',
   ...salute,'hurt','stun','death','revive','recall','taunt'
 ]:['q','w','guard','counter','e','rapid','r'];
 const rank=i=>{const n=sequence.indexOf(data.clips[i].id);return n<0?sequence.length:n};
 let saluteClips;
 function cameraGroup(c){
   if(!gunner||!salute.includes(c.id))return null;
   return saluteClips??=data.clips.filter(a=>salute.includes(a.id))
 }
 let rows=[],order=[],source=null,marks=[],repeat=false,repeatOverride=null;
 const element=(name,cls,text)=>{
   const el=document.createElement(name);
   if(cls)el.className=cls;
   if(text!=null)el.textContent=text;
   return el
 };
 const button=(id,label,title,click)=>{
   const b=element('button','',label);b.id=id;b.title=title;b.onclick=click;return b
 };
 document.body.classList.add('solo');
 document.title=studioName+' · 动作审阅室 | MobArena';
 if(gunner){
   icons[2]='<path d="M20 3v25m-4-20 4-5 4 5M3 11l7 4h20l7-4M3 11l1 6 16 10 16-10 1-6M16 17v15l-2 4h12l-2-4V17M16 30h8"/>';
   $('note').placeholder='例如：第四炮的后坐动作收得太快。';
   $('findJoint').placeholder='查找骨骼，如弩、手腕、弹仓';
 }
 aside.querySelector('.row span').textContent='动作库';
 $('doneEdit').textContent='返回动作库 ‹';
 $('doneEdit').addEventListener('click',()=>{if(narrow.matches)aside.classList.add('show')});
 $('importBtn').textContent='导入本版动作或批注…';
 const loop=button('repeat','','',()=>{
   if(!clip)return;
   if(cycling)$('cycle').click();
   repeatOverride=!repeat;syncMode();
   if(t>=1)play(true)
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
   aside.classList.toggle('show');reveal()
 });
 nav.prepend(library);
 const hints=element('div','libraryKeys');
 hints.innerHTML='<span><kbd>↑</kbd><kbd>↓</kbd> 换动作</span><span><kbd>←</kbd><kbd>→</kbd> 逐帧</span>';
 list.after(hints);
 const nowPlaying=element('span','songIcon');
 nowPlaying.innerHTML='<svg width="15" height="15" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"><path d="M2 6v4M6 3v10M10 4v8M14 7v2"/></svg>';
 new MutationObserver(()=>{
   if(!editor.active)reveal()
 }).observe(aside,{attributes:true,attributeFilter:['class']});
 function syncMode(){
   repeat=repeatOverride??(clip.loop!==false||['attack','attack2','crit','rapid'].includes(clip.id));
   loop.textContent=repeat?'循环':'单次';
   loop.title=repeat?'切换为单次播放（R）':'切换为循环播放（R）';
   loop.setAttribute('aria-pressed',String(repeat));loop.hidden=cycling;
   cycle.classList.toggle('on',cycling);
   cycle.textContent=cycling?'停止连播':'全部连播';
   cycle.setAttribute('aria-pressed',String(cycling))
 }
 function open(i){
   if(!clip)return;
   select(i);play(!editor.active);aside.classList.remove('show');
 }
 function advance(by){
   if(!clip||!order.length)return;
   open(order[(order.indexOf(which)+by+order.length)%order.length])
 }
 function makeList(){
   rows=[];order=[];list.replaceChildren();source=data;
   $('count').textContent=data.clips.length+' 段';
   const sections=new Map();
   const indices=data.clips.map((_,i)=>i);
   if(gunner)indices.sort((a,b)=>rank(a)-rank(b));
   for(const i of indices){
     const group=data.clips[i].group||'基础';
     if(!sections.has(group))sections.set(group,[]);
     sections.get(group).push(i)
   }
   for(const [name,items] of sections){
     if(!gunner&&name==='技能')items.sort((a,b)=>rank(a)-rank(b));
     const title=element('h3','',name);title.append(element('small','',pad(items.length)));list.append(title);
     for(const i of items){
       const c=data.clips[i],duration=((c.frames-1)/c.fps).toFixed(2);
       const el=button('state-'+c.id,'',c.cue||c.name,()=>open(i));
       el.dataset.id=c.id;
       el.append(element('small','sequence',pad(order.length+1)),element('span','clipTitle',c.name),
         element('span','savedGem'),element('small','clipDuration',duration+'s'));
       list.append(el);order.push(i);rows[i]=el
     }
   }
 }
 function reveal(){
   if(editor.active||!rows[which]||!list.clientHeight)return;
   const active=rows[which],a=active.getBoundingClientRect(),bounds=list.getBoundingClientRect();
   if(a.top<bounds.top||a.bottom>bounds.bottom)list.scrollTop+=(a.top+a.bottom-bounds.top-bounds.bottom)/2
 }
 function refresh(){
   if(source!==data)makeList();
   rows.forEach((el,i)=>{
     const id=key+'/'+data.clips[i].id,chosen=i===which;
     el.classList.toggle('on',chosen);el.setAttribute('aria-current',String(chosen));
     const dot=el.querySelector('.savedGem'),edited=editor.hasPoseFor(id),commented=!!notes[id];
     dot.classList.toggle('edited',edited);dot.classList.toggle('noted',commented);
     dot.title=edited&&commented?'已调整并批注':edited?'已调整姿势':commented?'已批注':''
   });
   if(rows[which])rows[which].prepend(nowPlaying);
   reveal()
 }
 function selectState(){
   syncMode();
   $('kicker').textContent=(gunner?'弩手':'弓手')+'  /  '+(clip.group||'动作');
   $('actionName').textContent=clip.name;
   if(gunner&&which>=7&&clip.effect){
     const slot=data.clips.slice(3,7).findIndex(c=>c.skillId===clip.skillId);
     if(slot>=0)$('clips').children[slot+3].classList.add('on')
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
      track.append(el)
   }
 }
 function phase(f){
   const at=marks.findLastIndex(m=>m.frame<=f+1);
   const fallback=clip.contact<0?clip.group||clip.name:f<clip.contact-1?'蓄势':f<=clip.contact+1?'发力':'收势';
   const text=at<0?fallback:marks[at].label;
   if($('hudtxt').textContent!==text)$('hudtxt').textContent=text;
   if(track.dataset.current!==String(at)){
     track.dataset.current=at;
     Array.from(track.children).forEach((e,i)=>e.classList.toggle('current',i===at))
   }
 }
 // Short inertial transition between previews. Never bake it into the
 // authored timeline, manual pose edits, recordings or frame inspection.
 let transition;
 function captureState(i,reset){
   transition=null;
   if(reset||editor.active||!clip||i===which)return;
   const next=data.clips[i];
   // Authored transitions match at the seams, including the kneeling shot sequence.
   if(gunner&&next&&(next.id==='revive'||clip.id==='revive'&&t<.82||
      salute.includes(clip.id)&&salute.indexOf(next.id)===salute.indexOf(clip.id)+1))return;
   if(!next||next.id==='respawn'||clip.id==='death'||clip.id==='respawn'&&t<.82||
      clip.id==='taunt'&&t>.2&&t<.81||next.id==='release'&&clip.id==='aim'||
      clip.id==='draw_in'&&next.id==='aim'||clip.id==='guard'&&next.id==='counter')return;
   transition={elapsed:0,duration:.145,oldCam:cam.position.clone(),oldRotation:cam.quaternion.clone(),
     bones:bones.map(b=>[b,b.position.clone(),b.quaternion.clone(),b.scale.clone()])}
 }
 function mixState(){
   if(!transition)return;
   let x=Math.min(1,transition.elapsed/transition.duration);
   setCam();
   if(x>=1){transition=null;return}
   const old=1-x*x*(3-2*x);
   for(const [b,pos,rot,size] of transition.bones){
     if(projectile.test(b.name))continue;
     b.position.lerp(pos,old);b.quaternion.slerp(rot,old);b.scale.lerp(size,old)
   }
   cam.position.lerp(transition.oldCam,old);
   cam.quaternion.slerp(transition.oldRotation,old);
   player.updateMatrixWorld(true)
 }
 function stopMix(){
   if(transition){transition=null;setCam()}
 }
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
   return true
 }
 return {selectState,refresh,phase,tick,shortcut,captureState,mixState,stopMix,cameraGroup}
})();