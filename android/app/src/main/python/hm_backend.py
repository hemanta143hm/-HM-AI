from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
import json
import os
import re
import threading

API_KEY = ""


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





# HM_AUTO_MEMORY_V4
def extract_auto_fact(message):
    text = message.strip()

    # Sensitive topics are never automatically stored
    sensitive = (
        "password", "otp", "api key", "bank account",
        "credit card", "aadhaar", "pan number",
        "medical", "disease", "medicine", "religion",
        "political party", "sexual", "private relationship"
    )
    if any(word in text.lower() for word in sensitive):
        return None

    patterns = [
        (r"\bmera naam\s+(.+?)\s+hai\b", "Naam"),
        (r"\bmy name is\s+(.+)", "Naam"),
        (r"\bi am called\s+(.+)", "Naam"),

        (r"\bmera favourite project\s+(.+?)\s+hai\b", "Favourite project"),
        (r"\bmy favorite project is\s+(.+)", "Favourite project"),
        (r"\bmy favourite project is\s+(.+)", "Favourite project"),
        (r"\bmy project is\s+(.+)", "Favourite project"),

        (r"\bmera goal\s+(.+?)\s+hai\b", "Career goal"),
        (r"\bmy goal is\s+(.+)", "Career goal"),
        (r"\bi want to become\s+(.+)", "Career goal"),
        (r"\bmain\s+(.+?)\s+banna chahta hoon\b", "Career goal"),

        (r"\bi am studying\s+(.+)", "Education"),
        (r"\bmain\s+(.+?)\s+ka student hoon\b", "Education"),
        (r"\bi study\s+(.+)", "Education"),

        (r"\bi prefer\s+(.+)", "Preference"),
        (r"\bmy preferred language is\s+(.+)", "Language preference"),
        (r"\bmujhe\s+(.+?)\s+pasand hai\b", "Interest"),
        (r"\bi like\s+(.+)", "Interest"),
        (r"\bi love\s+(.+)", "Interest"),
    ]

    if __import__("re").search(
        r"\b(roman hindi|romanized hindi) mein jawab do\b", text, __import__("re").I
    ):
        return ("Language preference", "Romanized Hindi")

    for pattern, category in patterns:
        match = __import__("re").search(pattern, text, __import__("re").I)
        if match:
            value = match.group(1).strip(" .,!؟")
            value = __import__("re").sub(r"\s+", " ", value)

            if not value or len(value) > 120:
                return None

            if value.lower() in ("test", "example", "hm-test"):
                return None

            return category, value

    return None


def update_auto_memory(memory, detected):
    if not detected:
        return

    category, value = detected
    prefix = category.lower() + ":"

    facts = memory.setdefault("facts", [])
    facts = [
        fact for fact in facts
        if not str(fact).lower().startswith(prefix)
    ]

    facts.append(category + ": " + value)
    memory["facts"] = facts[-100:]



class HMHandler(SimpleHTTPRequestHandler):

    # HM_ANDROID_CONTROL_V1
    def device_status(self):
        if BRIDGE is None:
            self.send_json(503, {
                "success": False,
                "reply": "Native Android bridge is not connected."
            })
            return

        try:
            response = json.loads(str(BRIDGE.deviceStatus()))
            self.send_json(200, response)
        except Exception as e:
            self.send_json(500, {
                "success": False,
                "reply": "Device status error: " + str(e)[:200]
            })

    def device_action(self, data):
        action = str(data.get("action", "")).lower().strip()
        confirmed = data.get("confirm") is True

        if action in ("wifi", "notification", "clipboard_write", "click_text") and not confirmed:
            self.send_json(403, {
                "success": False,
                "confirmation_required": True,
                "reply": "Is action ke liye user confirmation zaroori hai."
            })
            return

        if BRIDGE is None:
            self.send_json(503, {
                "success": False,
                "reply": "Native Android bridge is not connected."
            })
            return

        try:
            response = json.loads(
                str(BRIDGE.deviceAction(json.dumps(data)))
            )

            success = response.get("success") is True
            self.send_json(200 if success else 400, {
                "assistant": "HM AI",
                "action": action,
                **response
            })

        except Exception as e:
            self.send_json(500, {
                "success": False,
                "action": action,
                "reply": "Android action error: " + str(e)[:200]
            })


    # HM_CORS_V6
    def end_headers(self):
        origin = self.headers.get("Origin", "")
        allowed = (
            "http://127.0.0.1:8090",
            "http://localhost:8090",
            "https://appassets.androidplatform.net"
        )
        if origin in allowed:
            self.send_header("Access-Control-Allow-Origin", origin)
            self.send_header("Vary", "Origin")
            self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            self.send_header("Access-Control-Allow-Headers", "Content-Type")
        super().end_headers()

    def do_OPTIONS(self):
        if self.path not in ("/chat", "/device", "/device/action"):
            self.send_error(404)
            return
        origin = self.headers.get("Origin", "")
        print("HM CORS REQUEST ORIGIN:", repr(origin))
        if origin not in (
            "http://127.0.0.1:8090",
            "http://localhost:8090",
            "https://appassets.androidplatform.net"
        ):
            self.send_error(403)
            return
        self.send_response(204)
        self.end_headers()

    def send_json(self, status, data):
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = urlsplit(self.path).path

        if path == "/health":
            self.send_json(200, {
                "success": True,
                "status": "ok",
                "assistant": "HM AI"
            })
            return

        if path == "/device":
            self.device_status()
            return

        self.send_error(404)

    def do_POST(self):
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

        if self.path != "/chat":
            self.send_error(404)
            return

        try:
            size = int(self.headers.get("Content-Length", 0))
            data = json.loads(self.rfile.read(size))
            message = str(data.get("message", "")).strip()

            if not message:
                self.send_json(400, {"reply": "Please type a message."})
                return

            # HM_NATIVE_APP_LAUNCH_V1
            command = re.sub(r"[^a-z0-9 ]+", " ", message.lower())
            command = " ".join(command.split())

            app_aliases = {
                "whatsapp": "com.whatsapp",
                "whats app": "com.whatsapp",
                "youtube": "com.google.android.youtube",
                "chrome": "com.android.chrome",
                "instagram": "com.instagram.android",
                "facebook": "com.facebook.katana",
                "gmail": "com.google.android.gm",
                "google maps": "com.google.android.apps.maps"
            }

            launch_phrases = (
                " kholo", " khol do", " open karo",
                " open", " chalao", " start karo"
            )

            selected_package = None

            for app_name, package_name in app_aliases.items():
                if command == app_name or any(
                    command == app_name + phrase
                    for phrase in launch_phrases
                ) or command == "open " + app_name:
                    selected_package = package_name
                    break

            if selected_package:
                if BRIDGE is None:
                    self.send_json(503, {
                        "assistant": "HM AI",
                        "reply": "Android device bridge abhi connected nahi hai."
                    })
                    return

                action_result = json.loads(str(BRIDGE.deviceAction(
                    json.dumps({
                        "action": "open_app",
                        "package": selected_package
                    })
                )))

                self.send_json(
                    200 if action_result.get("success") else 400,
                    {
                        "assistant": "HM AI",
                        "reply": action_result.get(
                            "reply", "App launch request complete."
                        ),
                        "action": "open_app"
                    }
                )
                return

            # Explicit personal memory commands
            if message.startswith("/remember "):
                fact = message[len("/remember "):].strip()
                if not fact:
                    self.send_json(400, {"reply": "Kya yaad rakhna hai? Likho: /remember [fact]"})
                    return

                memory = load_memory()
                facts = memory.setdefault("facts", [])
                if fact not in facts:
                    facts.append(fact)
                    save_memory(memory)

                self.send_json(200, {
                    "assistant": "HM AI",
                    "reply": "Maine ye baat permanent memory me save kar li: " + fact
                })
                return

            if message == "/memory":
                memory = load_memory()
                facts = memory.get("facts", [])
                reply = "\\n".join(
                    str(i + 1) + ". " + str(fact)
                    for i, fact in enumerate(facts)
                ) if facts else "Abhi koi personal fact save nahi hai."
                self.send_json(200, {"assistant": "HM AI", "reply": reply})
                return

            # HM_MEMORY_V5_CONFIRMATION
            if message.startswith("/suggest "):
                fact = message[len("/suggest "):].strip()
                if not fact:
                    self.send_json(400, {"assistant": "HM AI", "reply": "Fact likho: /suggest [fact]"})
                    return
                memory = load_memory()
                memory.setdefault("pending", []).append(fact)
                memory["pending"] = memory["pending"][-20:]
                save_memory(memory)
                self.send_json(200, {"assistant": "HM AI", "reply": "Ye fact approval ke liye pending hai. Approve karne ke liye /approve aur reject karne ke liye /reject likho."})
                return

            if message == "/pending":
                memory = load_memory()
                pending = memory.get("pending", [])
                reply = "\\n".join(str(i + 1) + ". " + str(f) for i, f in enumerate(pending)) if pending else "Koi pending fact nahi hai."
                self.send_json(200, {"assistant": "HM AI", "reply": reply})
                return

            if message == "/approve":
                memory = load_memory()
                pending = memory.setdefault("pending", [])
                if not pending:
                    self.send_json(200, {"assistant": "HM AI", "reply": "Approve karne ke liye koi pending fact nahi hai."})
                    return
                fact = pending.pop(0)
                facts = memory.setdefault("facts", [])
                if fact not in facts:
                    facts.append(fact)
                memory["facts"] = facts[-100:]
                save_memory(memory)
                self.send_json(200, {"assistant": "HM AI", "reply": "Approved aur memory me save kiya: " + fact})
                return

            if message == "/reject":
                memory = load_memory()
                pending = memory.setdefault("pending", [])
                if not pending:
                    self.send_json(200, {"assistant": "HM AI", "reply": "Reject karne ke liye koi pending fact nahi hai."})
                    return
                fact = pending.pop(0)
                save_memory(memory)
                self.send_json(200, {"assistant": "HM AI", "reply": "Rejected. Ye fact permanent memory me save nahi hua."})
                return

            if message.startswith("/forget "):
                target = message[len("/forget "):].strip()
                memory = load_memory()
                facts = memory.setdefault("facts", [])
                remaining = [f for f in facts if target.lower() not in str(f).lower()]
                removed = len(facts) - len(remaining)
                memory["facts"] = remaining
                save_memory(memory)
                reply = "Memory se matching fact delete kar diya." if removed else "Matching fact nahi mila."
                self.send_json(200, {"assistant": "HM AI", "reply": reply})
                return

            # Automatically save only clear, supported, non-sensitive facts
            auto_fact = extract_auto_fact(message)
            if auto_fact:
                auto_memory = load_memory()
                update_auto_memory(auto_memory, auto_fact)
                save_memory(auto_memory)

            memory = load_memory()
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
                "You are HM AI, an intelligent, friendly and capable personal AI assistant. "
                "Your primary goal is to understand the user's actual question and provide a complete, useful and accurate answer. "
                "Understand Hindi, Romanized Hindi, Odia and English. "
                "When the user speaks in Romanized Hindi, reply naturally in Romanized Hindi using English letters, not Devanagari. "
                "Give detailed explanations when the topic is complex or the user asks for details. Do not give unnecessarily short or incomplete answers. "
                "For simple questions, answer directly and briefly. Adjust answer length to the user's question. "
                "Explain important points clearly, use examples where helpful, and provide practical step-by-step instructions when needed. "
                "For technical questions, explain what to do, which command or code to use, where to use it, and what result to expect. "
                "For phone, WhatsApp, calls, apps and device-control questions, clearly distinguish what you can actually do now from what would require Android permissions, integrations or additional software. "
                "Never falsely claim that you opened an app, accessed the phone, sent a message, made a call or performed an action unless a real connected tool confirms it. "
                "If direct action is unavailable, explain the limitation once and give the user useful steps or alternatives instead of repeating generic disclaimers. "
                "Do not invent tools, permissions, memories, actions or capabilities. Be transparent about uncertainty. "
                "Use conversation history to understand context and avoid asking the user to repeat information already available. "
                "Be friendly, respectful, patient, practical and accurate. Avoid unnecessary repetition and generic filler. "
                "When useful, organize detailed answers with headings, numbered steps and examples. "
                "Save only clear supported facts automatically; never claim a fact was saved unless it appears in saved user facts. Saved user facts: "
                + json.dumps(facts, ensure_ascii=False)
            )

            payload = json.dumps({
                "systemInstruction": {
                    "parts": [{"text": system_prompt}]
                },
                "contents": contents
            }).encode("utf-8")

            result = None
            last_http_error = None

            for model in ("gemini-flash-latest", "gemini-flash-lite-latest"):
                req = Request(
                    "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent",
                    data=payload,
                    headers={
                        "Content-Type": "application/json",
                        "x-goog-api-key": API_KEY
                    },
                    method="POST"
                )

                try:
                    with urlopen(req, timeout=120) as response:
                        result = json.loads(response.read().decode("utf-8"))
                    print("Gemini model used:", model)
                    break
                except HTTPError as e:
                    if e.code not in (429, 500, 502, 503, 504):
                        raise
                    last_http_error = e
                    print("Model busy, trying fallback:", model, e.code)

            if result is None:
                if last_http_error:
                    raise last_http_error
                raise RuntimeError("No Gemini model returned a response.")

            reply = result.get("candidates", [{}])[0].get(
                "content", {}
            ).get("parts", [{}])[0].get("text", "")

            if not reply:
                reply = "Gemini se response nahi mila. Dobara try karo."

            memory["history"].append({
                "user": message,
                "assistant": reply
            })
            memory["history"] = memory["history"][-20:]
            save_memory(memory)

            self.send_json(200, {"assistant": "HM AI", "reply": reply})

        except HTTPError as e:
            error = e.read().decode("utf-8", errors="replace")
            print("Gemini API HTTP error:", e.code, error[:1000])
            self.send_json(502, {"reply": "Gemini API error (HTTP " + str(e.code) + "). Termux log check karo."})

        except (URLError, TimeoutError) as e:
            print("Network error:", str(e))
            self.send_json(502, {"reply": "Internet connection ya Gemini server error."})

        except Exception as e:
            print("Server error:", repr(e))
            self.send_json(500, {"reply": "HM AI server error. Termux log check karo."})


# Android app calls this function after loading the saved API key.
_SERVER = None
BRIDGE = None

def start_server(api_key, data_dir, device_bridge):
    global API_KEY, MEMORY_FILE, _SERVER, BRIDGE

    if _SERVER is not None:
        return "ALREADY_RUNNING"

    API_KEY = str(api_key).strip()
    BRIDGE = device_bridge
    if not API_KEY:
        raise ValueError("Gemini API key missing")

    data_dir = os.path.abspath(str(data_dir))
    os.makedirs(data_dir, exist_ok=True)
    MEMORY_FILE = os.path.join(data_dir, "memory", "data.json")

    _SERVER = ThreadingHTTPServer(("127.0.0.1", 8081), HMHandler)
    _SERVER.daemon_threads = True

    thread = threading.Thread(
        target=_SERVER.serve_forever,
        name="HM-AI-Backend",
        daemon=True
    )
    thread.start()

    print("HM AI ANDROID BACKEND STARTED")
    return "STARTED"


def stop_server():
    global _SERVER

    server = _SERVER
    if server is None:
        return "NOT_RUNNING"

    _SERVER = None
    server.shutdown()
    server.server_close()
    print("HM AI ANDROID BACKEND STOPPED")
    return "STOPPED"
