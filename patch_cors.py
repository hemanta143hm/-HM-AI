from pathlib import Path

p = Path("main.py")
s = p.read_text()

marker = "    # HM_CORS_V6\n"

if marker in s:
    raise SystemExit("CORS patch already installed.")

addition = '''    # HM_CORS_V6
    def end_headers(self):
        origin = self.headers.get("Origin", "")
        allowed = (
            "http://127.0.0.1:8090",
            "http://localhost:8090"
        )
        if origin in allowed:
            self.send_header("Access-Control-Allow-Origin", origin)
            self.send_header("Vary", "Origin")
            self.send_header("Access-Control-Allow-Methods", "POST, OPTIONS")
            self.send_header("Access-Control-Allow-Headers", "Content-Type")
        super().end_headers()

    def do_OPTIONS(self):
        if self.path != "/chat":
            self.send_error(404)
            return
        origin = self.headers.get("Origin", "")
        if origin not in (
            "http://127.0.0.1:8090",
            "http://localhost:8090"
        ):
            self.send_error(403)
            return
        self.send_response(204)
        self.end_headers()

'''

needle = "    def send_json(self, status, data):"

if needle not in s:
    raise SystemExit("Handler location nahi mila. File unchanged.")

s = s.replace(needle, addition + needle, 1)
p.write_text(s)
print("HM AI CORS V6 INSTALLED")
