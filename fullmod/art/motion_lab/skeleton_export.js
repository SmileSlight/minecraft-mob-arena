// Capture only the rendered hero and stage. No microphone or desktop permissions.
(()=>{
 const save=(blob,name)=>{
   const a=element('a');
   a.download=name;a.href=URL.createObjectURL(blob);a.click();
   setTimeout(()=>URL.revokeObjectURL(a.href),30000)
 };
 function element(tag,txt){const el=document.createElement(tag);if(txt)el.textContent=txt;return el}
 function add(id,text,container,action){
   const el=element('button',text);el.id=id;el.onclick=action;$(container).append(el);return el
 }
 const mime=window.MediaRecorder&&['video/mp4;codecs=avc1.4d002a','video/mp4;codecs=avc1.42001f','video/mp4','video/webm;codecs=vp9']
    .find(m=>MediaRecorder.isTypeSupported(m));
 const ext=mime?.startsWith('video/mp4')?'mp4':'webm';
 const btn=add('recordClip','录制 '+ext.toUpperCase(),'pose',record);
 btn.title='从头录制一段，保留当前角度、速度和姿势修改';
 add('recordFile','录制当前动作 · '+ext.toUpperCase(),'fileMenu',record);
 add('getModel','下载原始骨架与动作 · Blender','fileMenu',()=>{
    const bytes=Uint8Array.from(atob(SKELETON_BLEND),c=>c.charCodeAt(0));
    save(new Blob([bytes],{type:'application/octet-stream'}),studioName+'.blend')
 }).title='包含本版全部原始动作。手调姿势请另存为动作和批注 JSON。';
 const dialog=element('dialog');dialog.id='recording';
 const title=element('strong'),desc=element('p'),progress=element('progress'),cancel=element('button','取消录制');
 dialog.append(title,desc,progress,cancel);document.body.append(dialog);
 let abort;
 dialog.oncancel=e=>{e.preventDefault();abort?.()};cancel.onclick=()=>abort?.();
 function error(){
  title.textContent='录制未完成';
  desc.textContent='请用新版 Edge 或 Chrome 重试，并在录制期间保持页面可见。';
  progress.hidden=true;cancel.textContent='关闭';abort=()=>dialog.close()
 }
 window.addEventListener('keydown',e=>{if(dialog.open&&e.key!=='Escape')e.stopImmediatePropagation()},true);
 function record(){
   if(dialog.open||!clip)return;
   if(cycling)$('cycle').click();
   editor.finish();
   const wasPlaying=playing,before=t,skel=showBones;
   play(false);showBones=false;
   dialog.showModal();title.textContent='正在录制 · '+clip.name;
   desc.textContent='只录制当前视角的模型动作。请保持页面可见，完成后自动下载。';
   progress.hidden=false;progress.value=0;cancel.textContent='取消录制';
   const length=1000*(clip.frames-1)/clip.fps/speed;
   let recorder,stream,ended=false,raf,failed=false;
   const canvas=element('canvas');canvas.width=1280;canvas.height=720;
   const ctx=canvas.getContext('2d',{alpha:false});
   const sky=ctx.createRadialGradient(645,295,10,640,310,810);
   sky.addColorStop(0,'#254559');sky.addColorStop(1,'#06101c');
   function frameAt(u){
      t=u;render();
      const canvas3d=web.domElement,scale=Math.min(canvas.width/canvas3d.width,canvas.height/canvas3d.height);
      const w=scale*canvas3d.width,h=scale*canvas3d.height;
      ctx.fillStyle=sky;ctx.fillRect(0,0,canvas.width,canvas.height);
      ctx.drawImage(canvas3d,(canvas.width-w)*.5,(canvas.height-h)*.5,w,h);
      progress.value=u
   }
   function visibility(){if(document.hidden)stop(false)}
   function stop(ok){
      if(ended)return;ended=true;failed=!ok;
      cancelAnimationFrame(raf);document.removeEventListener('visibilitychange',visibility);
      if(recorder?.state==='recording')recorder.stop();
      stream?.getTracks().forEach(t=>t.stop());
      showBones=skel;t=before;render();play(wasPlaying);
      dialog.close()
   }
   abort=()=>stop(false);
   const name=studioName+'-'+clip.name+'-'+speed+'x.'+ext;
   try{
     if(!mime)throw Error('unsupported');
     const chunks=[];
     stream=canvas.captureStream(40);
     recorder=new MediaRecorder(stream,{mimeType:mime,videoBitsPerSecond:6500000});
     recorder.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)};
     recorder.onstop=()=>{
       if(failed)return;
       if(chunks.length)save(new Blob(chunks,{type:mime}),name);
       else{dialog.showModal();error()}
     };
     recorder.onerror=()=>{if(!ended){stop(false);dialog.showModal();error()}};
     document.addEventListener('visibilitychange',visibility);
     frameAt(0);recorder.start();
     let begin;
     function frame(time){
        begin??=time;
        const u=(time-begin)/length;
        frameAt(Math.min(1,u));
        if(time-begin>=length+80)stop(true);
        else raf=requestAnimationFrame(frame)
     }
     raf=requestAnimationFrame(frame)
   }catch{stop(false);dialog.showModal();error()}
 }
})();
