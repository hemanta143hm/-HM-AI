from pathlib import Path

p = Path("index.html")
s = p.read_text()

if "HM_ANDROID_DASHBOARD_V1" in s:
    print("Dashboard already installed. No changes made.")
    raise SystemExit(0)

if "</style>" not in s or "<footer>" not in s or "</script>" not in s:
    raise SystemExit("Required HTML markers missing. File unchanged.")

css = r"""
/* HM_ANDROID_DASHBOARD_V1 */
.hm-device-panel {
  margin: 24px 0;
  padding: 20px;
  border: 1px solid rgba(0,255,150,.35);
  border-radius: 16px;
  background: rgba(0,20,14,.82);
  box-shadow: 0 0 22px rgba(0,255,130,.08);
  color: #caffdf;
}
.hm-device-panel h2 {
  color: #00ff99;
  text-align: center;
  font-size: 19px;
  letter-spacing: 2px;
}
.hm-device-status {
  text-align: center;
  color: #aaffd0;
  font-size: 12px;
  margin: 12px 0;
  overflow-wrap: anywhere;
}
.hm-device-grid {
  display: grid;
  grid-template-columns: repeat(2,minmax(0,1fr));
  gap: 12px;
}
.hm-device-card {
  min-width: 0;
  padding: 14px;
  border: 1px solid rgba(0,255,150,.22);
  border-radius: 12px;
  background: rgba(0,40,25,.45);
}
.hm-device-card h3 {
  margin: 0 0 12px;
  color: #00ff99;
  font-size: 13px;
}
.hm-device-card button {
  margin: 4px 3px 4px 0;
  padding: 9px 12px;
  border: 1px solid #00e994;
  border-radius: 8px;
  background: #003b28;
  color: #caffdf;
  font-weight: bold;
}
.hm-device-card button:active {
  background: #00784c;
}
.hm-device-card input[type=range],
.hm-device-card input[type=text],
.hm-device-card textarea {
  width: 100%;
  box-sizing: border-box;
  margin: 7px 0;
}
.hm-device-card input[type=text],
.hm-device-card textarea {
  padding: 10px;
  border: 1px solid #087b50;
  border-radius: 8px;
  background: #001a12;
  color: white;
}
.hm-device-output {
  margin-top: 9px;
  font-size: 12px;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  color: #aaffd0;
}
@media(max-width:520px) {
  .hm-device-grid { grid-template-columns: 1fr; }
  .hm-device-panel { padding: 13px; }
}
/* END HM_ANDROID_DASHBOARD_V1 */
"""

html = r"""
<section class="hm-device-panel" id="hmDevicePanel">
  <h2>HM AI • ANDROID CONTROL</h2>
  <div class="hm-device-status" id="hmDeviceStatus">Connecting to Android...</div>

  <div class="hm-device-grid">
    <div class="hm-device-card">
      <h3>BATTERY STATUS</h3>
      <div id="hmBatteryInfo">Loading...</div>
      <button onclick="hmDeviceRefresh()">↻ REFRESH STATUS</button>
    </div>

    <div class="hm-device-card">
      <h3>FLASHLIGHT</h3>
      <button onclick="hmDeviceAction('torch','on')">FLASHLIGHT ON</button>
      <button onclick="hmDeviceAction('torch','off')">FLASHLIGHT OFF</button>
    </div>

    <div class="hm-device-card">
      <h3>SCREEN BRIGHTNESS</h3>
      <input id="hmBrightness" type="range" min="0" max="255" value="128"
        oninput="document.getElementById('hmBrightnessValue').textContent=this.value">
      <div>Level: <span id="hmBrightnessValue">128</span> / 255</div>
      <button onclick="hmDeviceAction('brightness',document.getElementById('hmBrightness').value)">APPLY BRIGHTNESS</button>
    </div>

    <div class="hm-device-card">
      <h3>MUSIC VOLUME</h3>
      <input id="hmVolume" type="range" min="0" max="15" value="7"
        oninput="document.getElementById('hmVolumeValue').textContent=this.value">
      <div>Level: <span id="hmVolumeValue">7</span> / 15</div>
      <button onclick="hmDeviceAction('volume',document.getElementById('hmVolume').value,{stream:'music'})">APPLY VOLUME</button>
    </div>

    <div class="hm-device-card">
      <h3>WI-FI CONTROL</h3>
      <button onclick="hmDeviceWifi('on')">WI-FI ON</button>
      <button onclick="hmDeviceWifi('off')">WI-FI OFF</button>
      <div class="hm-device-output">Android confirmation required.</div>
    </div>

    <div class="hm-device-card">
      <h3>CLIPBOARD</h3>
      <button onclick="hmDeviceAction('clipboard_read')">READ CLIPBOARD</button>
      <input id="hmClipboardInput" type="text" placeholder="Text to copy">
      <button onclick="hmDeviceClipboardWrite()">COPY TEXT</button>
      <div id="hmClipboardOutput" class="hm-device-output"></div>
    </div>

    <div class="hm-device-card">
      <h3>NOTIFICATION</h3>
      <input id="hmNotificationTitle" type="text" placeholder="Notification title">
      <input id="hmNotificationMessage" type="text" placeholder="Notification message">
      <button onclick="hmDeviceNotify()">SEND NOTIFICATION</button>
    </div>
  </div>
</section>
"""

js = r"""
// HM_ANDROID_DASHBOARD_V1
const HM_DEVICE_API = 'http://127.0.0.1:8081';

function hmDeviceStatus(message) {
  document.getElementById('hmDeviceStatus').textContent = message;
}

async function hmDeviceRequest(path, body) {
  const options = body ? {
    method: 'POST',
    headers: {'Content-Type':'application/json'},
    body: JSON.stringify(body)
  } : {};

  const response = await fetch(HM_DEVICE_API + path, options);
  const data = await response.json();

  if (!response.ok || data.success === false) {
    throw new Error(data.reply || data.error || ('HTTP ' + response.status));
  }
  return data;
}

async function hmDeviceRefresh() {
  hmDeviceStatus('Reading Android status...');
  try {
    const data = await hmDeviceRequest('/device');
    const b = data.battery;
    const batteryBox = document.getElementById('hmBatteryInfo');

    if (b && typeof b === 'object') {
      batteryBox.textContent =
        'Battery: ' + (b.percentage ?? 'N/A') + '%' +
        '\nStatus: ' + (b.status ?? 'N/A') +
        '\nCharging: ' + (b.plugged ?? 'N/A') +
        '\nTemperature: ' + (b.temperature ?? 'N/A');
    } else {
      batteryBox.textContent = 'Battery data unavailable.';
    }

    if (Array.isArray(data.volume)) {
      const music = data.volume.find(x => x.stream === 'music');
      if (music && Number.isFinite(Number(music.volume))) {
        document.getElementById('hmVolume').value = music.volume;
        document.getElementById('hmVolumeValue').textContent = music.volume;
      }
    }

    hmDeviceStatus('ANDROID CONNECTED • STATUS UPDATED');
  } catch (e) {
    hmDeviceStatus('CONNECTION ERROR: ' + e.message);
    document.getElementById('hmBatteryInfo').textContent = 'Unable to read battery.';
  }
}

async function hmDeviceAction(action, value, extra = {}) {
  hmDeviceStatus('Executing: ' + action + '...');
  try {
    const data = await hmDeviceRequest('/device/action', {
      action, value, ...extra
    });

    hmDeviceStatus(action.toUpperCase() + ' SUCCESS');
    if (action === 'clipboard_read') {
      document.getElementById('hmClipboardOutput').textContent =
        data.output || '(Clipboard empty)';
    }
    return data;
  } catch (e) {
    hmDeviceStatus(action.toUpperCase() + ' FAILED: ' + e.message);
    return null;
  }
}

async function hmDeviceWifi(value) {
  if (!confirm('Kya aap Wi-Fi ' + value.toUpperCase() + ' karna chahte hain?')) return;
  await hmDeviceAction('wifi', value, {confirm:true});
}

async function hmDeviceClipboardWrite() {
  const message = document.getElementById('hmClipboardInput').value;
  if (!message.trim()) {
    hmDeviceStatus('Pehle clipboard text likho.');
    return;
  }
  if (!confirm('Kya HM AI is text ko clipboard me copy kare?')) return;
  await hmDeviceAction('clipboard_write', null, {confirm:true, message});
}

async function hmDeviceNotify() {
  const title = document.getElementById('hmNotificationTitle').value.trim() || 'HM AI';
  const message = document.getElementById('hmNotificationMessage').value.trim();
  if (!message) {
    hmDeviceStatus('Notification message likho.');
    return;
  }
  if (!confirm('Kya Android par ye notification bhejna hai?')) return;

  await hmDeviceAction('notification', null, {
    confirm:true, title, message
  });
}

window.addEventListener('load', () => {
  setTimeout(hmDeviceRefresh, 1500);
});
// END HM_ANDROID_DASHBOARD_V1
"""

s = s.replace("</style>", css + "\n</style>", 1)
s = s.replace("<footer>", html + "\n<footer>", 1)

pos = s.rfind("</script>")
s = s[:pos] + js + "\n" + s[pos:]

p.write_text(s)
print("HM ANDROID DASHBOARD V1 INSTALLED")
