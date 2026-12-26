from pathlib import Path

p = Path("android/app/src/main/python/hm_backend.py")
s = p.read_text()

# Imports
if "import secrets" not in s:
    s = s.replace("import re\n", "import re\nimport secrets\nimport time\n", 1)

# Pending submission state
if "PENDING_SUBMISSION = None" not in s:
    marker = "_SERVER = None\nBRIDGE = None"
    if marker not in s:
        raise SystemExit("Backend globals nahi mile.")
    s = s.replace(
        marker,
        marker + "\nPENDING_SUBMISSION = None",
        1
    )

# Submission endpoints
if 'self.path == "/submission/prepare"' not in s:
    marker = "    def do_POST(self):\n"
    if marker not in s:
        raise SystemExit("do_POST method nahi mila.")

    routes = '''    def do_POST(self):
        global PENDING_SUBMISSION

        if self.path in (
            "/submission/prepare",
            "/submission/confirm",
            "/submission/cancel"
        ):
            try:
                size = int(self.headers.get("Content-Length", 0))
                if size <= 0 or size > 8192:
                    self.send_json(400, {"success": False, "reply": "Invalid request."})
                    return

                data = json.loads(self.rfile.read(size))
                if not isinstance(data, dict):
                    raise ValueError("Invalid request")

                if self.path == "/submission/prepare":
                    app = str(data.get("app", "")).strip().lower()
                    recipient = str(data.get("recipient", "")).strip()
                    draft = str(data.get("text", "")).strip()
                    label = str(data.get("submit_label", "Send")).strip()

                    if app not in ("whatsapp", "gmail", "youtube"):
                        self.send_json(400, {"success": False, "reply": "Unsupported app."})
                        return
                    if not recipient or not draft:
                        self.send_json(400, {"success": False, "reply": "Recipient aur message dono zaroori hain."})
                        return
                    if label.lower() not in ("send", "post", "publish", "comment"):
                        self.send_json(400, {"success": False, "reply": "Invalid submission control."})
                        return

                    token = secrets.token_urlsafe(24)
                    PENDING_SUBMISSION = {
                        "token": token,
                        "app": app,
                        "recipient": recipient,
                        "text": draft,
                        "label": label,
                        "expires": time.time() + 120
                    }

                    self.send_json(200, {
                        "success": True,
                        "confirmation_required": True,
                        "token": token,
                        "app": app,
                        "recipient": recipient,
                        "text": draft,
                        "submit_label": label,
                        "reply": app + " par " + recipient +
                                 " ke liye ye message taiyar hai: " +
                                 draft + ". " + label + " kar doon?"
                    })
                    return

                if self.path == "/submission/cancel":
                    PENDING_SUBMISSION = None
                    self.send_json(200, {
                        "success": True,
                        "reply": "Pending message cancel kar diya."
                    })
                    return

                pending = PENDING_SUBMISSION
                token = str(data.get("token", ""))

                if not data.get("confirm") is True:
                    self.send_json(403, {
                        "success": False,
                        "reply": "Explicit confirmation required."
                    })
                    return

                if not pending or not secrets.compare_digest(
                    token, pending.get("token", "")
                ):
                    self.send_json(403, {
                        "success": False,
                        "reply": "Confirmation expired ya invalid hai. Dobara prepare karo."
                    })
                    return

                if time.time() > pending["expires"]:
                    PENDING_SUBMISSION = None
                    self.send_json(403, {
                        "success": False,
                        "reply": "Confirmation expire ho gaya. Message dobara prepare karo."
                    })
                    return

                if BRIDGE is None:
                    self.send_json(503, {
                        "success": False,
                        "reply": "Native Android bridge is not connected."
                    })
                    return

                # Verify destination and exact draft are still visible.
                screen = json.loads(str(BRIDGE.deviceAction(
                    json.dumps({"action": "screen_text"})
                )))
                visible = str(screen.get("reply", "")).casefold()

                if not screen.get("success") or (
                    pending["recipient"].casefold() not in visible
                    or pending["text"].casefold() not in visible
                ):
                    PENDING_SUBMISSION = None
                    self.send_json(409, {
                        "success": False,
                        "reply": "Screen par recipient ya exact message verify nahi hua. Kuch send nahi kiya."
                    })
                    return

                # Consume token before attempting the click; no replay.
                PENDING_SUBMISSION = None

                result = json.loads(str(BRIDGE.deviceAction(
                    json.dumps({
                        "action": "click_text",
                        "target": pending["label"],
                        "confirm": True
                    })
                )))

                self.send_json(
                    200 if result.get("success") else 400,
                    {
                        "success": result.get("success") is True,
                        "reply": (
                            "Submission button click ho gaya. App mein status verify karo."
                            if result.get("success")
                            else result.get("reply", "Submission button click nahi hua.")
                        )
                    }
                )
                return

            except Exception as e:
                self.send_json(400, {
                    "success": False,
                    "reply": "Submission request error: " + str(e)[:160]
                })
                return

'''
    s = s.replace(marker, routes, 1)

p.write_text(s)
print("SECURE SUBMISSION ENDPOINTS ADDED")
