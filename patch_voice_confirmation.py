from pathlib import Path

p = Path("index.html")
s = p.read_text()

if "HM_SUBMISSION_CONFIRMATION_V1" in s:
    print("Confirmation frontend already patched.")
else:
    marker = "async function send(){"
    if marker not in s:
        raise SystemExit("send() function nahi mila.")

    helpers = r'''// HM_SUBMISSION_CONFIRMATION_V1
let hmPendingSubmission = null;

async function hmPrepareSubmission(app, recipient, text, submitLabel = "Send") {
 const response = await fetch(HM_DEVICE_API + "/submission/prepare", {
  method: "POST",
  headers: {"Content-Type":"application/json"},
  body: JSON.stringify({
   app, recipient, text, submit_label: submitLabel
  })
 });
 const data = await response.json();

 if (!response.ok || !data.success) {
  throw new Error(data.reply || "Message prepare nahi hua.");
 }

 hmPendingSubmission = {
  token: data.token,
  app: data.app,
  recipient: data.recipient,
  text: data.text,
  submit_label: data.submit_label
 };

 document.getElementById("response").textContent = data.reply;
 speak(data.reply);
 return data;
}

async function hmResolveSubmission(approved) {
 if (!hmPendingSubmission) return;

 const pending = hmPendingSubmission;

 try {
  if (!approved) {
   const response = await fetch(HM_DEVICE_API + "/submission/cancel", {
    method: "POST",
    headers: {"Content-Type":"application/json"},
    body: JSON.stringify({})
   });
   const data = await response.json();
   hmPendingSubmission = null;
   document.getElementById("response").textContent =
    data.reply || "Message cancel kar diya.";
   speak(data.reply || "Message cancel kar diya.");
   return;
  }

  const response = await fetch(HM_DEVICE_API + "/submission/confirm", {
   method: "POST",
   headers: {"Content-Type":"application/json"},
   body: JSON.stringify({
    token: pending.token,
    confirm: true
   })
  });

  const data = await response.json();
  hmPendingSubmission = null;

  document.getElementById("response").textContent =
   data.reply || "Submission result unavailable.";
  speak(data.reply || "Submission result unavailable.");

 } catch (error) {
  hmPendingSubmission = null;
  document.getElementById("response").textContent =
   "Confirmation error: " + error.message;
  speak("Confirmation mein error aa gaya. Message send nahi kiya.");
 }
}

function hmHandleSubmissionAnswer(text) {
 const answer = text.toLowerCase().trim();

 if (/^(haan|ha|yes|send karo|bhej do|kar do|post karo|confirm)$/.test(answer)) {
  hmResolveSubmission(true);
  return true;
 }

 if (/^(nahi|nahin|no|cancel|stop|mat bhejo|mat karo)$/.test(answer)) {
  hmResolveSubmission(false);
  return true;
 }

 return false;
}

'''
    s = s.replace(marker, helpers + marker, 1)

    old = ''' let v=input.value.trim();
 if(!v)return;

 let out=document.getElementById('response');'''
    new = ''' let v=input.value.trim();
 if(!v)return;

 if(hmPendingSubmission && hmHandleSubmissionAnswer(v)){
  input.value='';
  return;
 }

 let out=document.getElementById('response');'''

    if old not in s:
        raise SystemExit("send() input section nahi mila.")
    s = s.replace(old, new, 1)

    old = '''  if(speaking)return;

  if(!waitingForCommand){'''
    new = '''  if(speaking)return;

  // Pending Send/Post confirmation can be answered without wake word.
  if(hmPendingSubmission && hmHandleSubmissionAnswer(lower)){
   return;
  }

  if(!waitingForCommand){'''

    if old not in s:
        raise SystemExit("Voice result insertion point nahi mila.")
    s = s.replace(old, new, 1)

    p.write_text(s)
    print("VOICE CONFIRMATION FRONTEND PATCHED")
