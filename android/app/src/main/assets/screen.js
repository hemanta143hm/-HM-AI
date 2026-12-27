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

 async function show(q,video){
  panel.style.display='block'; body.textContent='Dhoondh raha hoon: '+q;
  try{
   const u='https://commons.wikimedia.org/w/api.php?action=query&format=json&origin=*&generator=search&gsrnamespace=6&gsrlimit=6&gsrsearch='+encodeURIComponent((video?'filetype:video ':'filetype:bitmap ')+q)+'&prop=imageinfo&iiprop=url&iiurlwidth=480';
   const d=await (await fetch(u)).json();
   const list=Object.values((d.query||{}).pages||{}).map(p=>p.imageinfo&&p.imageinfo[0]).filter(Boolean);
   body.textContent=list.length?'':'Kuchh nahi mila. English naam try karein.';
   list.forEach(i=>{const m=document.createElement(video?'video':'img');m.src=video?i.url:(i.thumburl||i.url);if(video){m.controls=true;m.preload='metadata';}m.style.cssText='width:100%;margin-top:8px;border-radius:10px';body.appendChild(m);});
  }catch(e){body.textContent='Internet se load nahi hua.';}
 }

 const next=window.send, box=document.getElementById('cmd');
 window.send=function(){
  const v=box.value.trim().replace(/^(hm ai|hm)[ ,]+/i,'').replace(/[.!?]+$/,'');
  let m=v.match(/^(photo|video) (.+)$/i)||v.match(/^(?:show )?(.+?) (?:ki |ka |ke )?(photos?|videos?) ?(?:dikhao|dikha do|show)?$/i);
  if(m && !/whatsapp|instagram|message|camera|youtube/i.test(v)){
   const first=/^(photo|video)$/i.test(m[1]); const kind=first?m[1]:m[2], q=first?m[2]:m[1];
   box.value=''; show(q,/video/i.test(kind)); speak('AI screen par dikha raha hoon'); return;
  }
  return next.apply(this,arguments);
 };
})();
