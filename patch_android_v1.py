from pathlib import Path

p = Path("main.py")
s = p.read_text()

if "HM_ANDROID_CONTROL_V1" in s:
    raise SystemExit("Android Control V1 already installed.")

s = s.replace(
    "import re\n",
    "import re\nimport subprocess\n",
    1
)

marker = "class HMHandler(SimpleHTTPRequestHandler):"

device_methods = '''
class HMHandler(SimpleHTTPRequestHandler):

    # HM_ANDROID_CONTROL_V1
    def run_android(self, command, timeout=15):
        try:
            result = subprocess.run(
                command,
                capture_output=True,
                text=True,
                timeout=timeout
            )
            if result.returncode != 0:
                return {
                    "success": False,
                    "error": (result.stderr or result.stdout or "Command failed")[:500]
                }
            return {
                "success": True,
                "output": result.stdout.strip()[:2000]
            }
        except FileNotFoundError:
            return {"success": False, "error": "Android command unavailable."}
        except subprocess.TimeoutExpired:
            return {"success": False, "error": "Command timed out."}
        except Exception as e:
            return {"success": False, "error": str(e)[:300]}

    def device_status(self):
        battery = self.run_android(["termux-battery-status"])
        volume = self.run_android(["termux-volume"])

        battery_data = None
        volume_data = None

        if battery["success"]:
            try:
                battery_data = json.loads(battery["output"])
            except Exception:
                battery_data = battery["output"]

        if volume["success"]:
            try:
                volume_data = json.loads(volume["output"])
            except Exception:
                volume_data = volume["output"]

        self.send_json(200, {
            "assistant": "HM AI",
            "battery": battery_data,
            "volume": volume_data
        })

    def device_action(self, data):
        action = str(data.get("action", "")).lower().strip()
        value = data.get("value")
        confirmed = data.get("confirm") is True

        # Actions that need an explicit confirmation.
        if action in ("wifi", "notification", "clipboard_write") and not confirmed:
            self.send_json(403, {
                "success": False,
                "confirmation_required": True,
                "reply": "Is action ke liye user confirmation zaroori hai."
            })
            return

        if action == "torch":
            if value not in ("on", "off"):
                self.send_json(400, {"success": False, "reply": "Value on ya off honi chahiye."})
                return
            result = self.run_android(["termux-torch", value])

        elif action == "brightness":
            try:
                level = int(value)
                if not 0 <= level <= 255:
                    raise ValueError()
            except (ValueError, TypeError):
                self.send_json(400, {"success": False, "reply": "Brightness 0 se 255 ke beech honi chahiye."})
                return
            result = self.run_android(["termux-brightness", str(level)])

        elif action == "wifi":
            if value not in ("on", "off"):
                self.send_json(400, {"success": False, "reply": "Wi-Fi value on ya off honi chahiye."})
                return
            result = self.run_android(["termux-wifi-enable", value == "on" and "true" or "false"])

        elif action == "notification":
            title = str(data.get("title", "HM AI"))[:80]
            content = str(data.get("message", ""))[:300]
            if not content:
                self.send_json(400, {"success": False, "reply": "Notification message missing hai."})
                return
            result = self.run_android([
                "termux-notification",
                "--title", title,
                "--content", content
            ])

        elif action == "clipboard_read":
            result = self.run_android(["termux-clipboard-get"])

        elif action == "clipboard_write":
            content = str(data.get("message", ""))[:2000]
            result = self.run_android(["termux-clipboard-set", content])

        elif action == "volume":
            stream = str(data.get("stream", "music")).lower()
            if stream not in ("music", "alarm", "notification", "ring", "system", "call"):
                self.send_json(400, {"success": False, "reply": "Invalid volume stream."})
                return
            try:
                level = int(value)
                if not 0 <= level <= 15:
                    raise ValueError()
            except (ValueError, TypeError):
                self.send_json(400, {"success": False, "reply": "Volume level 0 se 15 ke beech rakho."})
                return
            result = self.run_android(["termux-volume", stream, str(level)])

        else:
            self.send_json(400, {
                "success": False,
                "reply": "Unknown ya unsupported Android action."
            })
            return

        self.send_json(200 if result["success"] else 500, {
            "assistant": "HM AI",
            "action": action,
            **result
        })

'''

if marker not in s:
    raise SystemExit("HMHandler class nahi mila. File unchanged.")

s = s.replace(marker, device_methods, 1)

s = s.replace(
    '"Access-Control-Allow-Methods", "POST, OPTIONS"',
    '"Access-Control-Allow-Methods", "GET, POST, OPTIONS"',
    1
)

s = s.replace(
    'if self.path != "/chat":\n            self.send_error(404)\n            return\n        origin = self.headers.get("Origin", "")',
    'if self.path not in ("/chat", "/device", "/device/action"):\n            self.send_error(404)\n            return\n        origin = self.headers.get("Origin", "")',
    1
)

s = s.replace(
    '    def do_GET(self):\n        path = urlsplit(self.path).path',
    '''    def do_GET(self):
        path = urlsplit(self.path).path

        if path == "/device":
            self.device_status()
            return
''',
    1
)

s = s.replace(
    '    def do_POST(self):\n        if self.path != "/chat":',
    '''    def do_POST(self):
        if self.path == "/device/action":
            try:
                size = int(self.headers.get("Content-Length", 0))
                if size <= 0 or size > 4096:
                    self.send_json(400, {"success": False, "reply": "Invalid request size."})
                    return
                data = json.loads(self.rfile.read(size))
                if not isinstance(data, dict):
                    raise ValueError("Invalid JSON object")
                self.device_action(data)
            except Exception as e:
                self.send_json(400, {"success": False, "reply": "Invalid device request."})
            return

        if self.path != "/chat":''',
    1
)

p.write_text(s)
print("HM ANDROID CONTROL V1 INSTALLED")
