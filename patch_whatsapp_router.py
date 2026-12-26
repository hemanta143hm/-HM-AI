from pathlib import Path
import re

p = Path("android/app/src/main/python/hm_backend.py")
s = p.read_text()

anchor = '            # HM_NATIVE_APP_LAUNCH_V1'
if s.count(anchor) != 1:
    raise SystemExit("Router anchor mismatch. No changes made.")

patch = r'''
            # HM_WHATSAPP_DIRECT_COMMAND_PARSER_V1
            # Parse explicit one-time WhatsApp send instructions.
            wa_match = re.match(
                r"^(?P<recipient>.+?)\s+ko\s+"
                r"(?:whatsapp|whats\s+app)"
                r"(?:\s+(?:par|me|mein))?\s+"
                r"(?:message|msg)\s+"
                r"(?:bhejo|bhej\s+do|send\s+karo|karo)\s+"
                r"(?P<text>.+)$",
                command,
                re.IGNORECASE
            )

            if wa_match:
                wa_recipient = wa_match.group("recipient").strip()
                wa_text = wa_match.group("text").strip()

                if not wa_recipient or not wa_text:
                    self.send_json(400, {
                        "assistant": "HM AI",
                        "reply": "Contact aur exact message dono batao."
                    })
                    return

                if BRIDGE is None:
                    self.send_json(503, {
                        "assistant": "HM AI",
                        "reply": "Android device bridge connected nahi hai."
                    })
                    return

                opened = json.loads(str(BRIDGE.deviceAction(json.dumps({
                    "action": "open_app",
                    "package": "com.whatsapp"
                }))))

                self.send_json(
                    200 if opened.get("success") else 400,
                    {
                        "assistant": "HM AI",
                        "action": "whatsapp_message_request",
                        "recipient": wa_recipient,
                        "message": wa_text,
                        "reply": (
                            "WhatsApp khol diya hai. Contact aur message ko "
                            "verify karke hi aage badhna hoga. Is build mein "
                            "automatic sending abhi enabled nahi hai."
                            if opened.get("success")
                            else opened.get("reply", "WhatsApp open nahi hua.")
                        )
                    }
                )
                return

'''

s = s.replace(anchor, patch + anchor, 1)
p.write_text(s)
print("WhatsApp direct-command parser added.")
