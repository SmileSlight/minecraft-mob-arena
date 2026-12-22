const $=s=>document.getElementById(s),v=$('movie'),store='mob-arena-motion-all-seen-v1';
const node=(tag,text,cls)=>{let o=document.createElement(tag);if(text)o.textContent=text;if(cls)o.className=cls;return o};
const all=%%HEROES%%,byId=new Map(all.map(x=>[x.id,x])),data=all.filter(x=>x.id===x.base);
const dragon='ender_dragon',ground='ender_dragon_grounded';
let seen=new Set(),current,category='全部',shown=[],range=null,selected,raf;
try{
 const old=localStorage.getItem(store)??localStorage.getItem('mob-arena-motion-batch1-seen-v1')??'[]';
 seen=new Set(JSON.parse(old).filter(x=>byId.has(x)))
}catch{}
const count=all.reduce((n,h)=>n+h.count,0);
$('totals').textContent=data.length+' 位英雄　 ·　'+all.length+' 套骨架　 ·　'+count.toLocaleString()+' 段动作';
function reviewed(h){return seen.has(h.id)&&(h.id!==dragon||seen.has(ground))}
function roster(){
 const terms=$('find').value.trim().toLowerCase().split(/\s+/);
 const edition=$('edition').value;
 shown=data.filter(h=>{
  const fallback=h.id===dragon?byId.get(ground):null;
  const words=[h.name,h.no,h.id,h.weapon,h.passive,h.words,fallback?.words,...h.refs.map(r=>r[0])].join(' ').toLowerCase();
  return (!edition||h.group===edition)&&(category==='全部'||category===h.kind||category===fallback?.kind||category===(reviewed(h)?'已看':'待审阅'))&&terms.every(t=>words.includes(t))
 });
 $('grid').replaceChildren();
 for(const h of shown){
  const b=node('button',null,'item'),p=node('em'),img=node('img');
  b.id='hero-'+h.id;b.title=h.no+'　'+h.name+' · '+h.weapon;img.src=h.portrait;img.alt='';p.append(img);
  p.dataset.check=reviewed(h)?'✓':h.id===dragon&&(seen.has(h.id)||seen.has(ground))?'½':'';
  b.append(p,node('span',h.name));b.onclick=()=>show(h);$('grid').append(b)
 }
 if(!shown.length){
  const no=node('button','没有匹配的英雄，清除筛选');no.id='none';no.onclick=()=>{$('find').value='';$('edition').value='';$('filters').firstElementChild.click()};$('grid').append(no)
 }
 statusBar(false);
}
function statusBar(scroll){
 $('progress').textContent='已看 '+data.filter(reviewed).length+' / '+data.length;
 if(!current)return;
 const ok=seen.has(current.id);$('mark').classList.toggle('ok',ok);$('mark').textContent=ok?'✓ 已看':'标为已看';$('mark').setAttribute('aria-pressed',String(ok));
 for(const b of document.querySelectorAll('.item')){
  const on=b.id==='hero-'+current.base;b.classList.toggle('selected',on);b.setAttribute('aria-pressed',String(on));
  if(on&&scroll)b.scrollIntoView({block:'nearest',inline:'nearest'})
 }
}
function play(from=0,to=null){
 range=to===null?null:[from,to];cancelAnimationFrame(raf);raf=requestAnimationFrame(tick);v.controls=true;$('play').hidden=true;
 v.currentTime=from;v.play().catch(e=>{if(e.name!=='AbortError')$('play').hidden=false})
}
function tick(){
 if(!range||v.paused)return;
 if(!v.seeking&&v.currentTime>=range[1]-.012)v.currentTime=range[0];
 raf=requestAnimationFrame(tick)
}
v.onseeking=()=>{if(range&&(v.currentTime<range[0]-.12||v.currentTime>range[1]+.4))range=null};
v.onplay=()=>{cancelAnimationFrame(raf);tick()};
v.onended=()=>{if(range)play(...range)};
function choose(id,autoplay=false){
 const s=current.skills.find(s=>s.id===id)||current.actions.find(s=>s.id===id)||current.skills[2];
 selected=s;
 $('open').href='Heroes/'+current.base+'/MobArena-Motion.html#'+(current.id===ground?'grounded':'action')+'/'+s.id;
 $('compare').href='Compare.html#'+current.id+'/'+s.id;
 $('jump').value=s.id;
 for(const b of $('skills').children)b.classList.toggle('active',b.dataset.key===s.key);
 $('skill').textContent=(s.key?s.key+'　':'')+s.name;$('description').textContent=s.desc||s.cue;$('cue').textContent=s.cue;
 $('cue').parentElement.hidden=!(s.desc&&s.cue&&s.desc!==s.cue);
 if(autoplay)play(...s.sec)
}
function show(h,action){
 const path='Heroes/'+h.base+'/';
 current=h;range=null;cancelAnimationFrame(raf);v.pause();
 v.poster=path+h.files[0];v.src=path+h.files[1];v.controls=false;v.load();$('play').hidden=false;
 $('meta').textContent='手册 '+h.no+'　 /　'+h.kind+'　·　'+h.weapon;
 $('form').hidden=h.base!==dragon;$('form').textContent=h.id===ground?'切换翱翔':'切换栖落';
 $('name').textContent=h.id===dragon?'末影龙 · 翱翔':h.name;
 const info=[h.count+' 段动作',h.joints+' 根骨骼',h.frames.toLocaleString()+' 帧'];
 $('info').replaceChildren(...info.flatMap((s,i)=>i?[node('i'),node('span',s)]:[node('span',s)]));
 $('sheet').href=path+h.files[2];$('mp4').href=path+h.files[1];$('blend').href=path+h.files[3];
 $('extra').hidden=h.id!=='pillager';
 $('skills').replaceChildren();
 for(const s of h.skills){
  const b=node('button',null,'skill'),d=node('div');b.title='循环预览 · '+s.name;b.dataset.key=s.key;b.setAttribute('aria-label',b.title);
  if(s.icon){const img=node('img');img.src=s.icon;img.alt='';b.append(img)}
  d.append(node('b',s.key),node('small',s.name.split(' · ')[0]));b.append(d);b.onclick=()=>choose(s.id,true);$('skills').append(b)
 }
 $('jump').replaceChildren(...h.actions.slice().sort((a,b)=>a.sec[0]-b.sec[0]).map((s,i)=>new Option(String(i+1).padStart(2,'0')+'　'+s.name,s.id)));
 choose(action||h.hot);
 $('links').replaceChildren();if(h.refs.length)$('links').append(node('span','手册动作参考'));for(const [name,url] of h.refs){const a=node('a',name+' ↗');a.href=url;a.target='_blank';a.rel='noopener noreferrer';$('links').append(a)}
 statusBar(true);try{history.replaceState(null,'','#'+h.id)}catch{}
}
$('form').onclick=()=>show(byId.get(current.id===dragon?ground:dragon),selected.id);
$('mark').onclick=()=>{const id=current.id;if(seen.has(id))seen.delete(id);else seen.add(id);try{localStorage.setItem(store,JSON.stringify([...seen]))}catch{}roster();statusBar(true)};
$('play').onclick=$('full').onclick=()=>play();
$('jump').onchange=e=>{choose(e.target.value,true);e.target.blur()};
$('again').onclick=()=>choose(selected.id,true);
$('find').oninput=roster;$('edition').onchange=roster;
for(const b of $('filters').children)b.onclick=()=>{category=b.textContent;for(const n of $('filters').children)n.classList.toggle('active',n===b);roster()};
window.addEventListener('keydown',e=>{
 if(e.target.matches('input,select,video')||e.ctrlKey||e.metaKey||e.altKey||e.repeat)return;
 if(['ArrowLeft','ArrowRight'].includes(e.key)&&shown.length){
   e.preventDefault();const i=shown.findIndex(h=>h.id===current.base);
   show(shown[i<0?0:(i+(e.key==='ArrowLeft'?-1:1)+shown.length)%shown.length]);return
 }
 const s=current.skills.find(s=>s.key===e.key.toUpperCase());if(s){e.preventDefault();choose(s.id,true)}
});
roster();const start=location.hash.slice(1).replace(/^roster\//,'').split('/');show(byId.get(start[0])||data[0],start[1]);
