// Runs inside the shared studio closure. The data and clip indices never change:
// notes, editor keys and the seven fixed shortcuts always refer to the same clip.
 const groupSelect=$('motionGroup'), query=$('motionSearch'),clear=$('clearFilter');
 const empty=element('p','','没有匹配的动作');
 empty.id='noMotions';empty.setAttribute('role','status');
 let entries=[],unfiltered=[];
 function prepareFilter(){
   unfiltered=order.slice();
   groupSelect.length=1;
   const categories=new Set();
   entries=source.clips.map(c=>{
     const group=c.group||'基础';categories.add(group);
     const action=c.skill||source.clips.slice(0,7).find(x=>x.skillId===c.skillId)?.id||c.id;
     const words=[c.name,c.id,group,c.effect?.name,c.cue,action].filter(Boolean).join(' ').toLowerCase();
     return {group,words,action};
   });
   for(const name of categories)groupSelect.add(new Option(name,'group-'+name));
   for(const [name,value] of [['已批注','notes'],['已调姿势','edits'],['循环动作','loop']])
     groupSelect.add(new Option(name,value));
   list.append(empty)
 }
 function applyFilter(scroll=false){
   if(!source)return;
   const category=groupSelect.value;
   const terms=query.value.trim().toLowerCase().split(/\s+/).filter(Boolean);
   const counts=new Map();
   order=unfiltered.filter(i=>{
     const c=source.clips[i],meta=entries[i],id=key+'/'+c.id;
     const hasCategory=!category||category==='group-'+meta.group||
        category==='notes'&&!!notes[id]||category==='edits'&&editor.hasPoseFor(id)||
        category==='loop'&&!!c.loop;
     const show=hasCategory&&terms.every(term=>/^[qwer]$/.test(term)?
        term===meta.action||term===c.id:meta.words.includes(term));
     rows[i].hidden=!show;
     if(show)counts.set(meta.group,(counts.get(meta.group)||0)+1);
     return show
   });
   for(const heading of list.querySelectorAll('h3')){
     const count=counts.get(heading.firstChild.textContent)||0;
     heading.hidden=count===0;
     heading.querySelector('small').textContent=pad(count)
   }
   const count=order.length;
   empty.hidden=count>0;
   const filtering=!!(category||terms.length);
   clear.disabled=!filtering;
   $('count').textContent=(filtering?count+' / ':'')+unfiltered.length+' 段';
   $('nextState').disabled=$('previousState').disabled=cycle.disabled=!count;
   if(!count&&cycling){cycling=false;syncMode()}
   if(!cycling)cycle.textContent=filtering?'连播 '+count+' 段':'全部连播';
   if(scroll)list.scrollTop=0
 }
 function resetFilter(){
   groupSelect.value=query.value='';
   applyFilter(true);reveal()
 }
 groupSelect.onchange=()=>{applyFilter(true);groupSelect.blur()};
 query.oninput=()=>applyFilter(true);
 query.onkeydown=e=>{
   if(e.isComposing)return;
   if(e.key==='Escape'){e.preventDefault();resetFilter();query.blur()}
   if(e.key==='Enter'&&order.length){e.preventDefault();query.blur();open(order[0])}
 };
 clear.onclick=resetFilter;
