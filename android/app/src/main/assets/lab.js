/* HM_CYBER_LAB_V1: offline learning and self-protection tools. Nothing attacks anything. */
(function(){
const css=document.createElement('style');
css.textContent=`
#labBtn{position:fixed;right:14px;bottom:18px;z-index:9000;width:64px;height:64px;border-radius:50%;border:2px solid #00ff9c;background:#001a10;color:#00ff9c;font:bold 13px monospace;box-shadow:0 0 20px #00ff9c;animation:labFloat 2.4s ease-in-out infinite alternate}
@keyframes labFloat{to{transform:translateY(-12px);box-shadow:0 0 34px #00ff9c}}
#lab{position:fixed;inset:0;z-index:9500;display:none;overflow:auto;background:rgba(0,8,5,.96);color:#aaffd0;font:14px/1.5 monospace;padding:calc(16px + env(safe-area-inset-top,0px)) 14px 30px}
#lab .grid{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin:12px 0}
#lab button{background:#00301d;color:#00ff9c;border:1px solid #00ff9c;border-radius:12px;padding:14px 8px;font:bold 13px monospace;box-shadow:0 0 10px rgba(0,255,156,.3);animation:labIn .4s both}
@keyframes labIn{from{opacity:0;transform:scale(.6) translateY(20px)}}
#lab textarea{width:100%;box-sizing:border-box;min-height:80px;background:#000;color:#00ff9c;border:1px solid #00ff9c;border-radius:10px;padding:10px;font:14px monospace}
#labOut{white-space:pre-wrap;word-break:break-all;margin-top:12px;border-left:3px solid #00ff9c;padding:8px 10px;min-height:40px}`;
document.head.appendChild(css);

const tools={
 password:['Password check',t=>{if(!t)return 'Ek test password likhiye (asli mat likhiye).';let s=0;if(t.length>=12)s++;if(t.length>=16)s++;if(/[a-z]/.test(t)&&/[A-Z]/.test(t))s++;if(/\d/.test(t))s++;if(/[^A-Za-z0-9]/.test(t))s++;if(/^(password|123456|qwerty)/i.test(t))s=0;return 'Strength: '+['Bahut kamzor','Kamzor','Theek','Accha','Majboot','Bahut majboot'][s];}],
 generate:['Strong password',()=>{const c='ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#$%&*';const r=new Uint32Array(16);crypto.getRandomValues(r);return Array.from(r,n=>c[n%c.length]).join('');}],
 link:['Link check',t=>{let u;try{u=new URL(/^https?:/i.test(t)?t:'https://'+t);}catch(e){return 'Sahi link paste karein.';}const w=[];if(u.protocol!=='https:')w.push('HTTPS nahi hai');if(/^\d+(\.\d+){3}$/.test(u.hostname))w.push('Naam ki jagah IP address hai');if(u.hostname.includes('xn--'))w.push('Milte-julte akshar wala domain');if(u.username)w.push('Link mein @ wala dhokha ho sakta hai');if(/bit\.ly|tinyurl|t\.co$/.test(u.hostname))w.push('Short link, asli address chhupa hai');if(u.hostname.split('.').length>4)w.push('Bahut lambe subdomain');return 'Domain: '+u.hostname+'\n'+(w.length?'Savdhan:\n- '+w.join('\n- '):'Aam warning nahi mili. Phir bhi safe hone ki guarantee nahi.');}],
 scam:['Scam message',t=>{if(!t)return 'Message paste karein.';const rules=[[/otp|pin|cvv|password/i,'OTP ya PIN ki baat'],[/urgent|immediately|turant|block|suspend/i,'Jaldi ka dabav'],[/lottery|winner|prize|reward|inaam/i,'Inaam ka laalach'],[/kyc|verify your|update.*account/i,'KYC ya account verify'],[/https?:\/\/|bit\.ly/i,'Link diya hai'],[/anydesk|teamviewer|apk/i,'App install karwana']];const f=rules.filter(r=>r[0].test(t)).map(r=>r[1]);return f.length?'Khatre ke nishan:\n- '+f.join('\n- ')+'\nOTP kisi ko na dein. Cyber helpline: 1930':'Saaf nishan nahi mila, phir bhi dhyan rakhein.';}],
 hash:['SHA-256 seekho',async t=>{const b=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(t));return Array.from(new Uint8Array(b),x=>x.toString(16).padStart(2,'0')).join('');}],
 cipher:['Caesar cipher',t=>t.replace(/[a-z]/gi,c=>{const b=c<='Z'?65:97;return String.fromCharCode((c.charCodeAt(0)-b+3)%26+b);})],
 base64:['Base64',t=>btoa(String.fromCharCode(...new TextEncoder().encode(t)))],
 checklist:['Phone safety',()=>'1. Screen lock lagayein\n2. Phone aur apps update rakhein\n3. 2-step verification ON karein\n4. Anjaan APK install na karein\n5. App permissions check karein'],
 unbase64:['Base64 decode',t=>{try{return new TextDecoder().decode(Uint8Array.from(atob(t),c=>c.charCodeAt(0)));}catch(e){return 'Sahi Base64 likhiye.';}}],
 binary:['Text to binary',t=>Array.from(new TextEncoder().encode(t),x=>x.toString(2).padStart(8,'0')).join(' ')],
 hex:['Text to hex',t=>Array.from(new TextEncoder().encode(t),x=>x.toString(16).padStart(2,'0')).join(' ')],
 urlenc:['URL encode',t=>encodeURIComponent(t)],
 morse:['Morse code',t=>{const m='.- -... -.-. -.. . ..-. --. .... .. .--- -.- .-.. -- -. --- .--. --.- .-. ... - ..- ...- .-- -..- -.-- --..'.split(' ');return t.toLowerCase().split('').map(c=>c===' '?'/':m[c.charCodeAt(0)-97]||c).join(' ');}],
 json:['JSON format',t=>{try{return JSON.stringify(JSON.parse(t),null,2);}catch(e){return 'JSON mein galti: '+e.message;}}],
 count:['Word count',t=>'Words: '+(t?t.split(/\s+/).length:0)+'\nCharacters: '+t.length],
 pin:['Random PIN',()=>{const r=new Uint32Array(1);crypto.getRandomValues(r);return String(r[0]%1000000).padStart(6,'0');}],
 uuid:['Random ID',()=>{const r=new Uint8Array(16);crypto.getRandomValues(r);return Array.from(r,x=>x.toString(16).padStart(2,'0')).join('');}]
};

const open=document.createElement('button');open.id='labBtn';open.textContent='CYBER LAB';
const lab=document.createElement('div');lab.id='lab';
lab.innerHTML='<b>&gt; HM CYBER LAB (learning + self safety)</b><div class="grid"></div><textarea id="labIn" placeholder="Yahan text ya link likhiye"></textarea><div id="labOut">Tool chuniye.</div>';
document.body.append(open,lab);
const grid=lab.querySelector('.grid'),inp=lab.querySelector('#labIn'),out=lab.querySelector('#labOut');
async function use(k){const r=await tools[k][1](inp.value.trim());out.textContent=tools[k][0]+':\n'+r;return r;}
Object.keys(tools).forEach((k,i)=>{const b=document.createElement('button');b.textContent=tools[k][0];b.style.animationDelay=(i*60)+'ms';b.onclick=()=>use(k);grid.appendChild(b);});
const close=document.createElement('button');close.textContent='CLOSE';close.onclick=()=>lab.style.display='none';grid.appendChild(close);
open.onclick=()=>lab.style.display='block';

// voice or typed commands
const next=window.send,box=document.getElementById('cmd');
const words={unbase64:/^base64 decode\b/i,binary:/^binary\b/i,hex:/^hex\b/i,urlenc:/^url encode\b/i,morse:/^morse\b/i,json:/^json format\b/i,count:/^word count\b/i,pin:/^random pin\b/i,uuid:/^random id\b/i,password:/^(password check|check password)\b/i,generate:/^(generate password|password banao)\b/i,link:/^(link check|check link)\b/i,scam:/^(scam check|check scam)\b/i,hash:/^hash\b/i,cipher:/^cipher\b/i,base64:/^base64\b/i,checklist:/^(phone safety|security checklist)\b/i};
window.send=async function(){
 const v=box.value.trim().replace(/^(hm ai|hm)[ ,]+/i,'');
 if(/^(open cyber lab|cyber lab( kholo)?)$/i.test(v)){box.value='';lab.style.display='block';speak('Cyber lab khul gaya');return;}
 if(/^(close cyber lab|cyber lab band karo)$/i.test(v)){box.value='';lab.style.display='none';return;}
 for(const k in words){const m=v.match(words[k]);if(m){box.value='';lab.style.display='block';inp.value=v.slice(m[0].length).trim();const r=await use(k);speak(['password','link','scam','checklist','count'].includes(k)?r:'Result screen par hai');return;}}
 return next.apply(this,arguments);
};
})();
