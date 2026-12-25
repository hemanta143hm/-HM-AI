from pathlib import Path

p = Path("index.html")
s = p.read_text()

start = s.find("function speak(text){")
end = s.find("\nasync function send(){", start)

if start == -1 or end == -1:
    raise SystemExit("Voice function nahi mila. File unchanged.")

new = r'''function speak(text){
 if(!('speechSynthesis' in window)){
  setVoiceStatus('VOICE NOT SUPPORTED');
  return;
 }

 const clean = String(text || '').replace(/[*_#`]/g,'').trim();
 if(!clean)return;

 speechSynthesis.cancel();

 const utterance = new SpeechSynthesisUtterance(clean);
 const voices = speechSynthesis.getVoices();

 const isHindi = /[\u0900-\u097F]/.test(clean) ||
   /\b(hai|hain|kya|kaise|aap|main|mera|nahi|ji|dhanyavaad|namaste)\b/i.test(clean);

 const preferred = isHindi
   ? voices.find(v => /^hi(-|_)/i.test(v.lang))
   : voices.find(v => /^en-IN$/i.test(v.lang)) ||
     voices.find(v => /^en(-|_)/i.test(v.lang));

 if(preferred){
  utterance.voice = preferred;
  utterance.lang = preferred.lang;
 }else{
  utterance.lang = isHindi ? 'hi-IN' : 'en-IN';
 }

 utterance.rate = 0.95;
 utterance.pitch = 1;

 utterance.onstart = () => {
  speaking = true;
  document.getElementById('core').classList.add('talking');
  setVoiceStatus('HM AI SPEAKING');
 };

 utterance.onend = () => {
  speaking = false;
  document.getElementById('core').classList.remove('talking');
  setVoiceStatus(voiceEnabled ? 'LISTENING FOR HM AI' : 'VOICE STANDBY');

  if(voiceEnabled && !recognition && document.visibilityState === 'visible'){
   setTimeout(startRecognition, 700);
  }
 };

 utterance.onerror = () => {
  speaking = false;
  document.getElementById('core').classList.remove('talking');
  setVoiceStatus('VOICE ERROR');
 };

 speechSynthesis.speak(utterance);
}
'''

s = s[:start] + new + s[end:]

# Wait for available browser voices before speaking.
marker = "function speak(text){"
if "HM_VOICE_V2" not in s:
    s = s.replace(marker, "/* HM_VOICE_V2 */\n" + marker, 1)

p.write_text(s)
print("HM AI VOICE V2 INSTALLED")
