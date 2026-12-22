// Extend skeleton_reel.SETUP with music-free, frame-indexed studio exports.
// A clean frame is also the source for the stills. No screen capture.
([W,H,fps])=>{
  const order=Array.from(document.querySelectorAll('#list button[data-id]'),e=>e.dataset.id);
  const clips=new Map(data.clips.map(c=>[c.id,c]));
  if(order.length!==clips.size || order.some(id=>!clips.has(id))) {
    order.splice(0,order.length,...clips.keys());
  }
  const ink='#eef6f5',gold='#f6cb81',teal='#8de3d5',slate='#a4c1cb';
  const pad=(n,width=2)=>String(n).padStart(width,'0');
  const font='"Microsoft YaHei UI","Microsoft YaHei",sans-serif';
  const mono='Consolas, monospace';
  const serif='Georgia, serif';
  const label=(ctx,s,x,y,size,color,weight=500,align='left',face=font,max=W)=>{
    ctx.font=weight+' '+size+'px '+face;
    ctx.textAlign=align;ctx.fillStyle=color;ctx.fillText(s,x,y,max)
  };
  const rect=(g,x,y,w,h,tint)=>{g.fillStyle=tint;g.fillRect(x,y,w,h)};
  function mark(g,x,y,d,color){
    g.save();g.translate(x,y);g.rotate(Math.PI*.25);
    rect(g,-d,-d,2*d,2*d,color);
    g.restore()
  }
  function emblem(g,x,y){
    g.save();g.translate(x,y);
    g.strokeStyle=gold;g.lineWidth=1.7;
    g.stroke(new Path2D('M0 -20L20 -8L20 8L0 20L-20 8L-20 -8Z M-19 -8L0 3L19 -8 M0 3V19'));
    mark(g,0,-6,4.3,teal);
    g.restore()
  }
  let shots,seconds;
  function plan(list){
    shots=list;
    seconds=shots.reduce((n,s)=>s.frames+n,0)/fps;
    return reel.plan(shots);
  }
  function paint(i,j){
    const canvas=reel.paint(i,j,true), g=canvas.getContext('2d');
    const shot=shots[i],c=clips.get(shot.id);
    const progress=Math.min(1,j/(shot.frames-1));
    const u=progress===1?1:progress*shot.reps%1;
    const at=Math.round(u*(c.frames-1));
    const signs=(c.marks||[]).filter(m=>m.frame<=at+1);
    const cue=signs.length?signs[signs.length-1].label:'';
    const x=40, right=W-x;
    const shade=g.createLinearGradient(0,H-170,0,H);
    shade.addColorStop(0,'#06111b00');shade.addColorStop(1,'#030914e7');
    rect(g,0,H-170,W,170,shade);
    emblem(g,x+20,53);
    label(g,'M O B   A R E N A',x+58,46,14,gold,600,'left',serif);
    label(g,data.name+'    /    动作审阅',x+57,74,19,ink,600);
    label(g,pad(i+1),right-58,62,30,ink,500,'right',serif);
    label(g,'/  '+pad(shots.length),right,61,19,slate,500,'right',serif);
    const category=/^[qwer]$/.test(c.id)?'技能   '+c.id.toUpperCase():(c.group||'动作');
    const timing=shot.rate===1?(shot.reps>1?'原速 × '+shot.reps:'原速'):'慢放  '+shot.rate+'×';
    label(g,category+'     /     '+timing,x,H-99,16,teal,600);
    label(g,c.name,x-2,H-54,32,ink,700,'left',font,W*.38);
    label(g,cue,right,H-80,20,gold,600,'right',font,W*.33);
    label(g,'F  '+pad(at+1,3)+'  /  '+pad(c.frames,3),right,H-52,16,slate,500,'right',mono);
    rect(g,x,H-26,W-2*x,2,'#b8d0d745');
    rect(g,x,H-26,(W-2*x)*u,2,teal);
    for(const m of c.marks||[])rect(g,x+(W-2*x)*(m.frame-1)/(c.frames-1),H-29,1,8,'#8db8c9');
    if(c.contact>=0)mark(g,x+(W-2*x)*c.contact/(c.frames-1),H-25,4,gold);
    return canvas
  }
  function stills(index){
    const cover=reel.paint(index,shots[index].at,true).toDataURL('image/jpeg',.97).split(',')[1];
    const cols=Math.min(4,shots.length),rows=Math.ceil(shots.length/cols);
    const tw=448,th=252,foot=54,padX=38,top=130,gap=14;
    const cvs=document.createElement('canvas');
    const w=cvs.width=padX*2+(tw+gap)*cols-gap,h=cvs.height=top+(th+foot+gap)*rows+14;
    const g=cvs.getContext('2d',{alpha:false});
    g.imageSmoothingEnabled=true;g.imageSmoothingQuality='high';
    const bg=g.createLinearGradient(0,0,w,h);
    bg.addColorStop(0,'#172c38');bg.addColorStop(.6,'#0a1521');bg.addColorStop(1,'#080f18');
    rect(g,0,0,w,h,bg);
    emblem(g,62,65);
    label(g,'M O B   A R E N A     /     M O T I O N   L A B',108,52,16,gold,600,'left',serif);
    label(g,data.name+'   ·   关键帧总览',105,99,33,ink,700);
    label(g,shots.length+' 段动作',w-padX,59,25,ink,600,'right');
    label(g,fps+' FPS    /    '+seconds.toFixed(1)+' s',w-padX,95,19,teal,500,'right',mono);
    shots.forEach((s,i)=>{
      const c=clips.get(s.id);
      const frame=reel.paint(i,s.at,true);
      const x=padX+(i%cols)*(tw+gap),y=top+Math.floor(i/cols)*(th+foot+gap);
      g.drawImage(frame,x,y,tw,th);
      const skill=/^[qwer]$/.test(c.id),color=skill?gold:teal;
      rect(g,x,y+th,tw,foot,skill?'#29272a':'#122431');
      rect(g,x,y+th,4,foot,color);
      label(g,skill?c.id.toUpperCase():pad(i+1),x+19,y+th+35,20,color,600,'left',mono);
      label(g,c.name,x+61,y+th+35,20,ink,600,'left',font,tw-155);
      label(g,'F '+pad(s.source+1,3),x+tw-16,y+th+34,16,slate,500,'right',mono);
      g.strokeStyle=skill?'#99734485':'#536e8159';g.strokeRect(x+.5,y+.5,tw-1,th+foot-1)
    });
    return {cover,sheet:cvs.toDataURL('image/jpeg',.95).split(',')[1]}
  }
  async function movie(acceleration){
    const cfg={codec:'avc1.4d0028', avc:{format:'annexb'}, width:W,height:H,framerate:fps,
      bitrate:6200000, hardwareAcceleration:acceleration,latencyMode:'realtime'};
    if(!(await VideoEncoder.isConfigSupported(cfg)).supported)throw Error('No '+acceleration+' H.264 encoder');
    const chunks=[];
    let failure,rejectQueue;
    const encoder=new VideoEncoder({
      output:chunk=>{
        const bytes=new Uint8Array(chunk.byteLength);
        chunk.copyTo(bytes);
        chunks.push([chunk.timestamp,bytes])
      },error:e=>{failure=e;rejectQueue?.(e)}
    });
    encoder.configure(cfg);
    const stamp=n=>Math.round(n*1e6/fps);
    let k=0;
    try{
      for(let i=0;i<shots.length;i++)for(let j=0;j<shots[i].frames;j++){
        if(failure)throw failure;
        // Bound GPU memory on long clips, and never drop a frame to keep up.
        if(encoder.encodeQueueSize>5)await new Promise((ok,fail)=>{
          rejectQueue=fail;
          encoder.ondequeue=()=>{encoder.ondequeue=rejectQueue=null;failure?fail(failure):ok()}
        });
        const canvas=paint(i,j),timestamp=stamp(k);
        const frame=new VideoFrame(canvas,{timestamp,duration:stamp(k+1)-timestamp});
        encoder.encode(frame,{keyFrame:j%(2*fps)===0});
        frame.close();k++
      }
      await encoder.flush();
      if(failure)throw failure;
      if(chunks.length!==k||chunks.some(([t],i)=>t!==stamp(i)))throw Error('Missing or reordered video frames');
      // Keep video bytes out of the browser automation protocol. Playwright
      // hands the temporary local file directly to the FFmpeg remuxer.
      const a=document.createElement('a');
      a.href=URL.createObjectURL(new Blob(chunks.map(c=>c[1]),{type:'application/octet-stream'}));
      a.download='review.264';
      a.click();
      return a.href
    } finally {
      if(encoder.state!=='closed')encoder.close()
    }
  }
  window.batchReel={plan,stills,movie,jpegs:(i,js)=>js.map(j=>paint(i,j).toDataURL('image/jpeg',.96).split(',')[1])};
  return {name:data.name,order,loops:data.clips.filter(c=>c.loop).map(c=>c.id)}
}
