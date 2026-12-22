// Batch 2 unified hub enhancer (runs inside roster mode review.html without modifying review.html).
(()=>{
  const tabNames=typeof HUB_TAB_NAMES!=='undefined'?HUB_TAB_NAMES:['骑乘与四足','翼行与悬浮','弹性与多足'];
  const studioLinks=typeof HUB_STUDIOS!=='undefined'?HUB_STUDIOS:{};
  document.title='MobArena · 第二批 24 英雄动作审阅中心';
  const nav=$('batches');
  if(nav){
    [...nav.children].forEach((btn,i)=>{
      if(tabNames[i])btn.innerHTML='<em>0'+(i+1)+'</em>'+tabNames[i];
    });
  }
  // Ensure initial hash points to a valid Batch 2 hero instead of 'skeleton'.
  const [route,req]=location.hash.slice(1).split('/');
  const cand=route==='roster'?req:route;
  if(!cand||!Object.hasOwn(CATALOG,cand)){
    const firstId=LIST[0]?.[0]||'spider_jockey';
    location.hash='#'+firstId;
  }
  const openBtn=$('openHeroStudio');
  function syncStudioLink(){
    if(!openBtn||!key)return;
    const base=key.replace('_grounded','');
    const info=studioLinks[base];
    if(!info)return;
    openBtn.href=info.href;
    const img=openBtn.querySelector('img');
    if(img&&CATALOG[base]?.portrait)img.src=CATALOG[base].portrait;
    const label=openBtn.querySelector('b');
    if(label)label.textContent=info.name+'专版';
    const badge=openBtn.querySelector('span');
    if(badge)badge.textContent=info.clips+' 段动作';
  }
  const obs=new MutationObserver(syncStudioLink);
  obs.observe($('heroName'),{childList:true,characterData:true,subtree:true});
  window.addEventListener('load',syncStudioLink);
})();
