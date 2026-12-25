from pathlib import Path

p = Path("main.py")
s = p.read_text(encoding="utf-8")

# 1. Memory functions
marker = 'if not API_KEY:\n    raise RuntimeError("Gemini API key missing in .env")\n'

helpers = '''

MEMORY_FILE = os.path.join(os.path.dirname(__file__), "memory", "data.json")

def load_memory():
    try:
        with open(MEMORY_FILE, "r", encoding="utf-8") as f:
            data = json.load(f)
        if not isinstance(data, dict):
            raise ValueError("Invalid memory format")
        data.setdefault("facts", [])
        data.setdefault("history", [])
        return data
    except (OSError, ValueError, json.JSONDecodeError):
        return {"facts": [], "history": []}

def save_memory(data):
    os.makedirs(os.path.dirname(MEMORY_FILE), exist_ok=True)
    temp_file = MEMORY_FILE + ".tmp"
    with open(temp_file, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    os.replace(temp_file, MEMORY_FILE)

'''

if marker not in s:
    raise SystemExit("ERROR: API marker nahi mila.")

if "def load_memory():" not in s:
    s = s.replace(marker, marker + helpers, 1)

# 2. Protect private memory folder
old_get = '''    def do_GET(self):
        path = urlsplit(self.path).path
        if path.startswith("/.env") or path.startswith("/.git"):
            self.send_error(403)
            return
        super().do_GET()
'''

new_get = '''    def do_GET(self):
        path = urlsplit(self.path).path
        if (path.startswith("/.env") or path.startswith("/.git")
                or path == "/memory" or path.startswith("/memory/")):
            self.send_error(403)
            return
        super().do_GET()
'''

if old_get in s:
    s = s.replace(old_get, new_get, 1)
elif 'path == "/memory"' not in s:
    raise SystemExit("ERROR: GET section nahi mila.")

# 3. Replace prompt and payload block
start = s.find("            prompt = (")
end = s.find("            result = None", start)

if start == -1 or end == -1:
    raise SystemExit("ERROR: Prompt boundaries nahi mile.")

new_block = '''            memory = load_memory()
            history = memory.get("history", [])[-20:]
            facts = memory.get("facts", [])

            contents = []
            for item in history:
                if isinstance(item, dict) and item.get("user") and item.get("assistant"):
                    contents.append({
                        "role": "user",
                        "parts": [{"text": str(item["user"])}]
                    })
                    contents.append({
                        "role": "model",
                        "parts": [{"text": str(item["assistant"])}]
                    })

            contents.append({
                "role": "user",
                "parts": [{"text": message}]
            })

            system_prompt = (
                "You are HM AI, a helpful personal assistant. "
                "Reply naturally in the language used by the user. "
                "You understand Hindi, Romanized Hindi, Odia and English. "
                "Be friendly, accurate and concise. "
                "Use conversation history for context. "
                "Saved user facts: "
                + json.dumps(facts, ensure_ascii=False)
            )

            payload = json.dumps({
                "systemInstruction": {
                    "parts": [{"text": system_prompt}]
                },
                "contents": contents
            }).encode("utf-8")

'''

s = s[:start] + new_block + s[end:]

# 4. Save successful conversation
save_marker = '''            if not reply:
                reply = "Gemini se response nahi mila. Dobara try karo."
'''

save_code = save_marker + '''
            memory["history"].append({
                "user": message,
                "assistant": reply
            })
            memory["history"] = memory["history"][-20:]
            save_memory(memory)
'''

if save_marker not in s:
    raise SystemExit("ERROR: Reply section nahi mila.")

if 'memory["history"].append' not in s:
    s = s.replace(save_marker, save_code, 1)

p.write_text(s, encoding="utf-8")
print("HM AI MEMORY PATCH APPLIED")
