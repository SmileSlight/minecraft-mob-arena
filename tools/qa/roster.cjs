// 在本机独立的一次性测试世界运行。脚本会清空两个测试账号的物品并设置测试场地，见 docs/handoff-0.9.0.zh-CN.md。
const mf=require('mineflayer');
const {setTimeout:wait}=require('node:timers/promises');
const {inspect}=require('node:util');
const assert=require('node:assert/strict');
const results=[];
const rec=(key,val)=>{ console.log(key,JSON.stringify(val));results.push([key,val]); };
async function bot(name){
 const b=mf.createBot({host:'127.0.0.1',port:25570,username:name,auth:'offline',version:'1.21.4',viewDistance:'tiny'});
 b.lines=[];b.on('messagestr',(msg,pos)=>{if(pos!=='game_info')b.lines.push(msg)});
 b.on('error',e=>console.error(e.message));
 await new Promise((ok,fail)=>{b.once('spawn',ok);b.once('end',r=>fail(Error(String(r))))});
 await wait(250);return b;
}
async function cmd(b,line,d=220){let i=b.lines.length;b.chat('/'+line);await wait(d);return b.lines.slice(i).join(' | ');}
const slot=(p,i)=>p.inventory.slots[i+36];
const meta=i=>inspect(i?.components,{depth:28});
async function click(b,i){await b.clickWindow(i,0,0);await wait(220);}
async function use(b,i){b.setQuickBarSlot(i);await wait(130);b.activateItem();await wait(350);b.deactivateItem();}
async function openHero(b,name){
 const s=b.currentWindow;assert(s,'selector should open index');
 const cell=s.slots.slice(0,54).find(i=>i&&meta(i).includes(name));assert(cell,'hero not listed: '+name);
 await click(b,cell.slot);assert(b.currentWindow?.slots[49],'detail controls');
}
async function run(a,b){
 await cmd(a,'gamemode survival ArenaTester');await cmd(a,'gamemode survival RosterGuest');
 await cmd(a,'mobcore leave');await cmd(b,'mobcore leave');
 for(const p of [a,b]){await cmd(a,'clear '+p.username);await cmd(a,'tp '+p.username+' 0.5 181 0.5');}
 await cmd(a,'item replace entity ArenaTester hotbar.7 with diamond 3');await cmd(a,'item replace entity ArenaTester hotbar.8 with emerald 2');
 await cmd(a,'item replace entity RosterGuest hotbar.7 with apple 3');await cmd(a,'item replace entity RosterGuest hotbar.8 with paper 2');
 await cmd(a,'mobcore icons local');await cmd(a,'mobcore selector');await cmd(b,'mobcore selector');
 assert(meta(slot(a,0)).includes('英雄名册'));
 await use(a,0);await openHero(a,'幻翼');assert(a.currentWindow.slots[20]&&a.currentWindow.slots[24]);
 await click(a,45);await click(a,53);assert(meta(a.currentWindow.slots[4]).includes('幻翼'));
 await click(a,49);assert(!a.currentWindow);assert(meta(slot(a,0)).includes('攻击范围'));
 assert(meta(slot(a,7)).includes('晋阶徽印')&&meta(slot(a,8)).includes('退出英雄'));
 await use(a,7);assert(meta(a.currentWindow?.slots[51]).includes('训练升级'));
 const old=await cmd(a,'mobcore status');await click(a,51);const next=await cmd(a,'mobcore status');assert(old!==next,'training level increments');
 a.closeWindow(a.currentWindow);await wait(220);await use(a,8);
 assert(meta(slot(a,0)).includes('英雄名册')&&slot(a,7).name==='diamond'&&slot(a,7).count===3&&slot(a,8).name==='emerald'&&slot(a,8).count===2);
 rec('OP unlocked trial access, training, leave token and slot escrow',true);
 await use(b,0);await openHero(b,'幻翼');assert(meta(b.currentWindow.slots[49]).includes('尚未解锁'));await click(b,49);assert(b.currentWindow);
 await click(b,47);await openHero(b,'骷髅');await click(b,49);
 assert(!b.currentWindow&&slot(b,7)?.name==='apple'&&slot(b,8)?.name==='paper');
 await cmd(b,'mobcore leave');assert(meta(slot(b,0)).includes('英雄名册'));
 rec('normal unlocked only, no OP tools, command returns selector',true);
 await use(a,0);await openHero(a,'骷髅');await click(a,49);await cmd(a,'mobcore xp ArenaTester 620');
 await cmd(a,'fill -5 180 -6 20 180 8 stone');await cmd(a,'fill -5 181 -6 20 186 8 air');await cmd(a,'tp RosterGuest -3.5 181 3.5');await cmd(a,'tp ArenaTester 0.5 181 0.5 -90 15');await cmd(a,'kill @e[tag=qa_ring9]');
 // Pitch 15 on a flat floor puts the ground anchor near x=6.53.
 const spots={center:6.53,gap:7.85,rim:9.26,outside:10.6};
 for(const[tag,x]of Object.entries(spots)){await cmd(a,'summon pig '+x+' 181 0.5 {NoAI:1b,PersistenceRequired:1b,Tags:["qa_ring9","'+tag+'"],attributes:[{id:"minecraft:max_health",base:500.0d},{id:"minecraft:knockback_resistance",base:1.0d}],Health:500.0f}');}
 console.log(await cmd(a,'mobcore cast 4',850));
 const seen=Object.values(a.entities).filter(e=>e.name==='item_display'&&inspect(e.metadata,{depth:23}).includes('skeleton/palisade'));
 rec('R participants',seen.map(e=>({x:e.position.x,y:e.position.y,central:inspect(e.metadata,{depth:23}).includes('palisade_core')})));assert(seen.length===3);
 const damage={};for(const tag of Object.keys(spots)){let hp=await cmd(a,'data get entity @e[tag='+tag+',limit=1] Health');damage[tag]=500-Number(hp.match(/([\d.]+)f\b/)[1]);}
 rec('R health difference',damage);assert(damage.center>0&&damage.rim>0&&damage.gap===0&&damage.outside===0);
 await wait(2700);assert(seen.every(e=>!a.entities[e.id]));await cmd(a,'kill @e[tag=qa_ring9]');
 console.log('ROSTER AND CENTRAL STAKE PASS');
}
(async()=>{let a,b;try{[a,b]=await Promise.all([bot('ArenaTester'),bot('RosterGuest')]);await run(a,b)}catch(e){console.error(e);process.exitCode=1}finally{a?.quit();b?.quit();setTimeout(()=>process.exit(process.exitCode||0),450)}})();
