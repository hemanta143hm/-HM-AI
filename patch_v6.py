from pathlib import Path
import shutil

p = Path("index.html")
s = p.read_text(encoding="utf-8")

if "HM_SMART_MEMORY_V6" in s:
    raise SystemExit("V6 already installed. Duplicate patch nahi lagaya.")

if "</style>" not in s or "<footer>" not in s or "</script>" not in s:
    raise SystemExit("Required HTML location nahi mila. File unchanged.")

shutil.copy2(p, "index.html.backup-v6")

css = r"""

/* HM_SMART_MEMORY_V6 */
.memory-panel {
  max-width: 900px;
  margin: 25px auto;
  padding: 20px;
  border: 1px solid #00d995;
  border-radius: 18px;
  background: rgba(0,18,12,.94);
  box-shadow: 0 0 22px rgba(0,255,156,.13);
}
.memory-heading {
  text-align: center;
  letter-spacing: 3px;
  font-size: 19px;
  margin: 4px 0 18px;
  text-shadow: 0 0 12px #00ff9c;
}
.memory-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin: 12px 0;
}
.memory-actions button, .memory-item button {
  min-width: 0;
  padding: 11px 15px;
  font-size: 13px;
  border-radius: 10px;
  cursor: pointer;
}
.memory-panel input {
  width: 100%;
  min-height: 48px;
  margin: 8px 0;
  font-size: 14px;
}
.memory-section-title {
  margin: 22px 0 10px;
  color: #aaffd9;
  letter-spacing: 2px;
  font-size: 13px;
}
.memory-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  margin: 8px 0;
  border: 1px solid rgba(0,255,156,.3);
  border-radius: 10px;
  background: rgba(0,50,32,.35);
  color: #d4ffeb;
  overflow-wrap: anywhere;
}
.memory-item span { flex: 1; min-width: 0; }
.memory-item button { background: #ff6464; color: #240000; }
.memory-item .approve { background: #00e99a; color: #002116; }
#memoryStatus {
  min-height: 22px;
  margin-top: 12px;
  text-align: center;
  color: #aaffd9;
  font-size: 12px;
}
@media(max-width:650px) {
  .memory-panel { padding: 14px; margin: 18px 0; }
  .memory-item { align-items: flex-start; }
  .memory-item button { padding: 9px; }
  .memory-actions button { flex: 1; }
}
"""

html = """
<section class="memory-panel" id="hmMemoryPanel">
  <h2 class="memory-heading">HM AI • SMART MEMORY</h2>

  <div class="memory-actions">
    <button onclick="hmLoadMemory()">↻ REFRESH</button>
  </div>

  <div class="memory-section-title">ADD NEW MEMORY</div>
  <input id="hmMemoryInput" type="text"
         placeholder="Example: I prefer Romanized Hindi"
         autocomplete="off">
  <div class="memory-actions">
    <button onclick="hmSuggestMemory()">＋ SUGGEST MEMORY</button>
  </div>

  <div class="memory-section-title">SAVED MEMORIES</div>
  <div id="hmSavedMemories">Loading...</div>

  <div class="memory-section-title">PENDING APPROVALS</div>
  <div id="hmPendingMemories">Loading...</div>

  <div id="memoryStatus" aria-live="polite">MEMORY DASHBOARD READY</div>
</section>
"""

js = r"""
// HM_SMART_MEMORY_V6
async function hmMemoryCommand(command) {
  const response = await fetch('/chat', {
    method: 'POST',
    headers: {'Content-Type': 'application/json'},
    body: JSON.stringify({message: command})
  });
  if (!response.ok) throw new Error('HTTP ' + response.status);
  return await response.json();
}

function hmMemoryStatus(message) {
  document.getElementById('memoryStatus').textContent = message;
}

function hmMemoryLines(reply) {
  return String(reply || '')
    .replace(/\\n/g, '\n')
    .split('\n')
    .map(x => x.replace(/^\s*\d+\.\s*/, '').trim())
    .filter(Boolean);
}

function hmCreateMemoryRow(text, buttonText, action, className) {
  const row = document.createElement('div');
  row.className = 'memory-item';

  const label = document.createElement('span');
  label.textContent = text;

  const button = document.createElement('button');
  button.textContent = buttonText;
  if (className) button.className = className;
  button.addEventListener('click', () => action(text));

  row.append(label, button);
  return row;
}

async function hmLoadMemory() {
  const saved = document.getElementById('hmSavedMemories');
  const pending = document.getElementById('hmPendingMemories');

  saved.textContent = 'Loading...';
  pending.textContent = 'Loading...';

  try {
    const a = await hmMemoryCommand('/memory');
    const b = await hmMemoryCommand('/pending');

    saved.replaceChildren();
    pending.replaceChildren();

    const facts = hmMemoryLines(a.reply);
    const waiting = hmMemoryLines(b.reply);

    if (!facts.length || facts[0].startsWith('Abhi koi personal fact')) {
      saved.textContent = 'No saved memories.';
    } else {
      facts.forEach(fact => {
        saved.appendChild(hmCreateMemoryRow(
          fact, 'DELETE',
          hmDeleteMemory, ''
        ));
      });
    }

    if (!waiting.length || waiting[0].startsWith('Koi pending fact')) {
      pending.textContent = 'No pending approvals.';
    } else {
      waiting.forEach(fact => {
        const row = document.createElement('div');
        row.className = 'memory-item';

        const label = document.createElement('span');
        label.textContent = fact;

        const approve = document.createElement('button');
        approve.textContent = 'APPROVE';
        approve.className = 'approve';
        approve.addEventListener('click', hmApproveMemory);

        const reject = document.createElement('button');
        reject.textContent = 'REJECT';
        reject.addEventListener('click', hmRejectMemory);

        row.append(label, approve, reject);
        pending.appendChild(row);
      });
    }

    hmMemoryStatus('MEMORY UPDATED');
  } catch (error) {
    saved.textContent = 'Could not load memories.';
    pending.textContent = 'Could not load approvals.';
    hmMemoryStatus('ERROR: ' + error.message);
  }
}

async function hmSuggestMemory() {
  const input = document.getElementById('hmMemoryInput');
  const fact = input.value.trim();
  if (!fact) {
    hmMemoryStatus('Pehle memory fact likho.');
    return;
  }

  try {
    const result = await hmMemoryCommand('/suggest ' + fact);
    hmMemoryStatus(result.reply);
    input.value = '';
    await hmLoadMemory();
  } catch (error) {
    hmMemoryStatus('ERROR: ' + error.message);
  }
}

async function hmApproveMemory() {
  try {
    const result = await hmMemoryCommand('/approve');
    hmMemoryStatus(result.reply);
    await hmLoadMemory();
  } catch (error) {
    hmMemoryStatus('ERROR: ' + error.message);
  }
}

async function hmRejectMemory() {
  try {
    const result = await hmMemoryCommand('/reject');
    hmMemoryStatus(result.reply);
    await hmLoadMemory();
  } catch (error) {
    hmMemoryStatus('ERROR: ' + error.message);
  }
}

async function hmDeleteMemory(fact) {
  if (!confirm('Is memory ko permanently delete karna hai?\\n\\n' + fact)) return;

  try {
    const result = await hmMemoryCommand('/forget ' + fact);
    hmMemoryStatus(result.reply);
    await hmLoadMemory();
  } catch (error) {
    hmMemoryStatus('ERROR: ' + error.message);
  }
}

window.addEventListener('load', () => {
  hmLoadMemory();
});
"""

s = s.replace("</style>", css + "\n</style>", 1)
s = s.replace("<footer>", html + "\n<footer>", 1)
s = s.replace("</script>", js + "\n</script>", 1)

p.write_text(s, encoding="utf-8")
print("HM SMART MEMORY V6 INSTALLED")
