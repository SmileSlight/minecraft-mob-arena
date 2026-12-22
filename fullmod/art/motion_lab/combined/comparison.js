const standard=['idle','move','attack','q','w','e','r'];
const slotTitles=['待机','移动','普攻','1 · Q','2 · W','3 · E','4 · R'];
const sidePane=document.querySelector('aside');
const narrowScreen=matchMedia('(max-width:710px)');
const rosterIds=LIST.flat().sort((a,b)=>CATALOG[a].number-CATALOG[b].number);
const baseId=id=>id.replace(/_grounded$/,'');
const known=id=>Object.hasOwn(CATALOG,id);
const names=id=>CATALOG[id].actions;
let searchResults=rosterIds;
let renderListKey='';
const catalogButtons=new Map();
const prepared=new Map(),pending=new Map();
const defaultMotion='attack';
const selector=$('motionSelect');

function phaseLabel(f){
 const m=clip.marks?.findLast?.(x=>x.frame<=f+1);
 const label=m?.label||(clip.contact<0?(clip.loop?'循环':'起势'):
      f<clip.contact-1?'蓄势':f<=clip.contact+1?'发力':'收势');
 if($('hudtxt').textContent!==label)$('hudtxt').textContent=label
}
function setLinks(){
 const base=baseId(key),action=encodeURIComponent(clip.id);
 $('switchStudio').href='./MobArena-Motion.html#'+key;
 $('openStudio').href='./Heroes/'+base+'/MobArena-Motion.html#'+(key.endsWith('_grounded')?'grounded':'action')+'/'+action;
 $('openStudio').title='打开'+data.name+'专版 · '+clip.name;
 const hash='#'+key+'/'+action;
 if(location.hash!==hash)history.replaceState(null,'',hash)
}
function shortcuts(){
 $('clips').replaceChildren();
 data.clips.slice(0,7).forEach((c,j)=>{
   const b=document.createElement('button');
   b.title=c.name+' · '+(c.effect?.summary||c.cue||data.basic);
   b.dataset.motion=c.id;
   if(c.icon){
     const img=document.createElement('img');img.alt='';img.src=c.icon;b.append(img)
   }else b.innerHTML='<svg viewBox="0 0 40 40" stroke="#bde1e4" stroke-width="2.2" fill="none" stroke-linecap="round">'+(icons[j]||icons[2])+'</svg>';
   const box=document.createElement('div'),hint=document.createElement('small'),name=document.createElement('strong');
   hint.textContent=slotTitles[j];
   name.textContent=(c.effect?.name||(j===2?CATALOG[key].weapon:c.name)).split(' · ')[0];
   box.append(hint,name);b.append(box);
   b.onclick=()=>{if(j===which){cycles=0;seek(0)}else select(j);play(!editor.active)};
   $('clips').append(b)
 });
 selector.replaceChildren();
 const groups=new Map();
 for(const [id,name,group] of names(key)){
   const label=standard.includes(id)?'七个常用动作':group||'其他动作';
   if(!groups.has(label)){
     const row=document.createElement('optgroup');row.label=label;groups.set(label,row);selector.append(row)
   }
   groups.get(label).append(new Option(name,id))
 }
}
function select(i,reset=false){
 editor.finish();
 which=i;clip=data.clips[i];t=0;cycles=0;
 if(reset)home();else frame();
 $('actionName').textContent=clip.name;
 $('role').textContent=clip.cue||data.basic;
 $('role').hidden=!clip.cue;
 showEffect();
 $('meta').textContent=bones.length+' 关节   /   '+((clip.frames-1)/clip.fps).toFixed(2)+' s   /   '+clip.fps+' FPS';
 $('peak').hidden=$('goto').hidden=clip.contact<0;$('peak').style.left=clip.contact/(clip.frames-1)*100+'%';
 for(const [j,b] of [...$('clips').children].entries()){
   b.classList.toggle('on',i===j);
   b.setAttribute('aria-pressed',String(i===j))
 }
 selector.value=clip.id;
 selector.title='共 '+names(key).length+' 段动作 · '+clip.name;
 setLinks();editor.selectClip();refresh();render()
}
function refresh(){
 const saved=!!notes[key+'/'+clip.id],count=Object.keys(notes).length;
 $('mark').textContent=saved?'已批注':'＋ 批注';$('mark').classList.toggle('on',saved);
 $('total').textContent=count;
 $('markCount').textContent=count?' · '+count+' 条批注':'';
 for(const [id,button] of catalogButtons){
   const current=baseId(key)===id;
   button.classList.toggle('on',current);button.setAttribute('aria-pressed',String(current));
   button.lastChild.hidden=!editor.hasMarks(id)
 }
}
function renderRoster(){
 const term=$('searchHero').value.trim().toLowerCase();
 $('clearHero').hidden=!term;
 const next=batch+'|'+term;
 if(renderListKey===next)return;
 renderListKey=next;
 const source=batch?LIST[batch-1]:rosterIds;
 searchResults=source.filter(id=>[id,CATALOG[id].name,CATALOG[id].weapon].join(' ').toLowerCase().includes(term));
 $('count').textContent=searchResults.length+' 位';
 $('emptyList').hidden=searchResults.length>0;
 $('cycle').disabled=!searchResults.length;
 $('list').replaceChildren(...searchResults.map(id=>catalogButtons.get(id)));
 [...$('batches').children].forEach((b,j)=>{
   b.classList.toggle('on',j===batch);b.setAttribute('aria-pressed',String(j===batch))
 });
 if(!searchResults.length&&cycling)$('cycle').click()
}

async function inflate(block){
 let bytes;
 if(Uint8Array.fromBase64)bytes=Uint8Array.fromBase64(block);
 else{const raw=atob(block);bytes=new Uint8Array(raw.length);for(let j=0;j<raw.length;j++)bytes[j]=raw.charCodeAt(j)}
 return await new Response(new Blob([bytes]).stream().pipeThrough(new DecompressionStream('gzip'))).json()
}
function once(id,reader){
 if(!pending.has(id))pending.set(id,reader().finally(()=>pending.delete(id)));
 return pending.get(id)
}
async function readHero(id,extras=false){
 if(!known(id))throw Error('未找到这个英雄');
 const actor=prepared.get(id)||await once(id,()=>inflate(BUNDLES[id]));
 prepared.delete(id);prepared.set(id,actor);
 if(prepared.size>4)prepared.delete(prepared.keys().next().value);
 if(extras&&actor.clips.length===7){
   const extra=await once('extra-'+id,()=>inflate($('extra-'+id).textContent));
   if(actor.clips.length===7)actor.clips.push(...extra)
 }
 return actor
}
function suggested(id,wanted){
 const rows=names(id);
 const index=typeof wanted==='number'?wanted:rows.findIndex(c=>c[0]===wanted);
 if(index>=0&&index<rows.length)return index;
 const slot=standard.indexOf(clip?.skill);
 return slot>=0?slot:2
}
async function load(id,wanted=clip?.id||defaultMotion){
 if(!known(id))return;
 const serial=++token;
 const i=suggested(id,wanted);
 $('loading').textContent='正在读取骨骼动画…';$('loading').hidden=false;
 try{
   const actor=await readHero(id,i>=7);
   if(serial!==token)return;
   const replaced=actor!==data;
   if(replaced){
     editor.finish();key=id;data=actor;
     const entry=CATALOG[key];
     $('kicker').textContent=entry.weapon;
     $('motionMenu').firstChild.textContent='全部动作 · '+entry.actions.length;
     $('heroName').textContent=data.name;
     $('dragon').hidden=!key.startsWith('ender_dragon');
     $('dragon').textContent=key.endsWith('_grounded')?'切换翱翔':'切换栖落';
     build();shortcuts()
   }
   const sameSlot=clip?.id===data.clips[i].id;
   // Rotation is deliberately retained when comparing the same action across
   // different rigs. The camera fits each new silhouette separately.
   select(i,!clip||replaced&&!sameSlot);
   play(!editor.active);$('loading').hidden=true;sidePane.classList.remove('show');
   const card=catalogButtons.get(baseId(key));
   if(card?.isConnected)card.scrollIntoView({block:'nearest'})
 }catch(error){
   if(serial!==token)return;
   $('loading').textContent='动作读取失败，请重新选择英雄。';console.error(error)
 }
}
function cycleNext(){
 const at=searchResults.indexOf(baseId(key));
 if(!searchResults.length)return;
 play(false);
 const id=key==='ender_dragon'&&at>=0?'ender_dragon_grounded':searchResults[(at+1)%searchResults.length];
 load(id)
}

function openRoute(){
 const [route,arg,extra]=location.hash.slice(1).split('/');
 const list=route==='roster',id=list?arg:route;
 batch=0;$('searchHero').value='';renderRoster();
 load(known(id)?id:'skeleton',(list?extra:arg)||defaultMotion).then(()=>{
   if(list)sidePane.classList.add('show')
 })
}
for(const id of rosterIds){
 const b=document.createElement('button'),img=document.createElement('img'),name=document.createElement('span'),mark=document.createElement('i');
 b.dataset.id=id;b.title=CATALOG[id].name+' · '+CATALOG[id].weapon;
 img.src=CATALOG[id].portrait;img.alt='';img.decoding='async';
 name.textContent=CATALOG[id].name;
 mark.textContent='•';mark.hidden=true;
 b.append(img,name,mark);b.onclick=()=>load(id);
 catalogButtons.set(id,b)
}
$('cycle').onclick=()=>{
 cycling=!cycling;cycles=0;
 $('cycle').classList.toggle('on',cycling);$('cycle').textContent=cycling?'■　停止连播':'▷　同动作连播';
 if(cycling){
   if(!searchResults.includes(baseId(key)))load(searchResults[0]);
   else{t=0;play(true)}
   sidePane.classList.remove('show')
 }
};
$('dragon').onclick=()=>load(key==='ender_dragon'?'ender_dragon_grounded':'ender_dragon');
selector.onchange=()=>{load(key,selector.value);selector.blur()};
$('searchHero').oninput=renderRoster;
$('searchHero').onkeydown=e=>{
 if(e.key==='Enter'&&searchResults.length){e.preventDefault();load(searchResults[0]);e.target.blur()}
 if(e.key==='Escape')$('clearHero').click()
};
$('clearHero').onclick=()=>{$('searchHero').value='';renderRoster();$('searchHero').focus()};
['全部英雄','第一批＋掠夺者','第二批'].forEach((label,i)=>{
 const b=document.createElement('button');
 b.textContent=label;
 const size=document.createElement('em');size.textContent=i?LIST[i-1].length:rosterIds.length;b.append(size);
 b.onclick=()=>{
   const show=batch!==i||!sidePane.classList.contains('show');
   if(editor.active)$('doneEdit').click();
   batch=i;$('searchHero').value='';renderRoster();
   sidePane.classList.toggle('show',show&&narrowScreen.matches)
 };
 $('batches').append(b)
});
