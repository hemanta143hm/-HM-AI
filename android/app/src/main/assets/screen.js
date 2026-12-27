/* HM_AI_SCREEN_V1: shows photos and videos from Wikimedia Commons (free, no key) */
(function(){
 const panel=document.createElement('div');
 panel.style.cssText='display:none;position:fixed;left:8px;right:8px;top:70px;max-height:62vh;overflow:auto;z-index:9800;background:#000d08;border:2px solid #00ff9c;border-radius:14px;box-shadow:0 0 18px #00ff9c;color:#aaffd0;font:12px monospace;padding:8px';
 panel.innerHTML='<div style="display:flex;justify-content:space-between;align-items:center"><b>AI SCREEN</b><button style="background:#00ff9c;border:0;border-radius:8px;padding:5px 12px">CLOSE</button></div><div></div>';
 const body=panel.lastElementChild;
 panel.querySelector('button').onclick=()=>{panel.style.display='none';body.textContent='';};
 const btn=document.createElement('button');btn.textContent='AI SCREEN';
 btn.style.cssText='position:fixed;left:12px;bottom:20px;z-index:9000;border-radius:20px;border:2px solid #00ff9c;background:#001a10;color:#00ff9c;font:bold 12px monospace;padding:12px';
 btn.onclick=()=>{panel.style.display=panel.style.display==='none'?'block':'none';if(!body.textContent&&!body.firstChild)body.textContent='Bolo: "tiger ki photo dikhao" ya "video elephant"';};
 document.body.append(btn,panel);

 // HM_SCREEN_LOG_V1: show everything said and every answer
 function line(who,text){
  if(!body.querySelector('[data-log]'))body.textContent='';
  const d=document.createElement('div');d.dataset.log='1';d.textContent=who+': '+text;
  d.style.cssText='white-space:pre-wrap;word-break:break-word;margin-top:8px';
  body.appendChild(d);while(body.children.length>60)body.firstChild.remove();
  panel.style.display='block';panel.scrollTop=panel.scrollHeight;return d;
 }
 const res=document.getElementById('response');
 if(res)new MutationObserver(()=>{const t=res.textContent.trim();if(t&&t!=='HM AI IS THINKING...')line('HM AI',t);}).observe(res,{childList:true,characterData:true,subtree:true});

 let lastTopic='';
 async function api(host,params){
  return (await fetch('https://'+host+'/w/api.php?format=json&origin=*&action=query&'+params)).json();
 }
 async function show(q,kind){
  const card=line('HM AI','Dhoondh raha hoon: '+q);
  try{
   const video=kind==='video', term=q;
   const d=await api('commons.wikimedia.org','generator=search&gsrnamespace=6&gsrlimit='+(kind==='collage'?9:4)+'&gsrsearch='+encodeURIComponent((video?'filetype:video ':'filetype:bitmap|drawing ')+term)+'&prop=imageinfo&iiprop=url&iiurlwidth=480');
   const list=Object.values((d.query||{}).pages||{}).map(p=>p.imageinfo&&p.imageinfo[0]).filter(Boolean);
   card.textContent=list.length?term:'Kuchh nahi mila: '+term;
   if(kind==='collage')card.style.cssText+=';display:grid;grid-template-columns:repeat(3,1fr);gap:4px';
   list.forEach(i=>{const m=document.createElement(video?'video':'img');m.src=video?i.url:(i.thumburl||i.url);if(video){m.controls=true;m.preload='metadata';}
    m.style.cssText=kind==='collage'?'width:100%;aspect-ratio:1;object-fit:cover;border-radius:6px':'width:100%;margin-top:8px;border-radius:10px;background:#fff';card.appendChild(m);});
  }catch(e){card.textContent='Internet se load nahi hua.';}
 }

 function diagram(steps){ // boxes and arrows drawn from the AI's own steps
  const card=line('HM AI','Diagram');
  steps.slice(0,7).forEach((t,i)=>{
   if(i){const ar=document.createElement('div');ar.textContent='↓';ar.style.textAlign='center';card.appendChild(ar);}
   const n=document.createElement('div');n.textContent=String(t);n.style.cssText='border:2px solid #00ff9c;border-radius:10px;padding:8px;text-align:center';card.appendChild(n);
  });
 }
 window.hmShow=show; window.hmLog=line;
 const next=window.send, box=document.getElementById('cmd');
 window.send=async function(){
  const v=box.value.trim();
  if(!v)return;
  line('Aap',v); box.value='';
  let p={type:'other'};
  try{
   p=await (await fetch('http://127.0.0.1:8081/screen',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({message:v,last:lastTopic})})).json();
  }catch(e){}
  if(p.type==='agent'){
   if(!window.confirm('HM AI phone chala kar ye kaam kare?\n\n'+v+'\n\nRokne ke liye BG ON karke "ruko" boliye.'))return;
   line('HM AI','Kaam shuru kar raha hoon...');
   let r='Kaam shuru nahi hua.';
   try{r=(await (await fetch('http://127.0.0.1:8081/agent',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({goal:v})})).json()).reply||r;}catch(e){}
   document.getElementById('response').textContent=r; speak(r); return;
  }
  if(p.type==='command'&&p.command){
   const c=String(p.command).trim();
   const own={'camera off':()=>{if(hmCamStream)hmCameraStop();},'camera flip':()=>hmCameraFlip(),
    'background on':()=>document.querySelector('[title="Background listening ON"]').click(),
    'background off':()=>document.querySelector('[title="Background listening OFF"]').click()}[c.toLowerCase()];
   if(own){own();line('HM AI',c);return;}
   box.value=c;return next.apply(this,arguments);
  }
  if(!['photo','video','collage','diagram'].includes(p.type)){box.value=v;return next.apply(this,arguments);}
  lastTopic=String(p.query||v);
  const text=String(p.answer||'AI screen par dikha raha hoon');
  line('HM AI',text);
  if(p.type==='diagram'&&Array.isArray(p.steps)&&p.steps.length)diagram(p.steps);
  else show(lastTopic,p.type);
  speak(text);
 };
})();
