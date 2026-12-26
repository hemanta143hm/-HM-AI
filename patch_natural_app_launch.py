from pathlib import Path

p = Path("android/app/src/main/python/hm_backend.py")
s = p.read_text()

start = s.find("            selected_package = None")
end = s.find("            # Explicit personal memory commands", start)

if start < 0 or end < 0:
    raise SystemExit("App launch section nahi mila.")

replacement = '''            selected_package = None
            selected_app = None

            app_aliases = {
                "whatsapp": "com.whatsapp",
                "whats app": "com.whatsapp",
                "youtube": "com.google.android.youtube",
                "gmail": "com.google.android.gm",
                "instagram": "com.instagram.android",
                "facebook": "com.facebook.katana",
                "chrome": "com.android.chrome",
                "google maps": "com.google.android.apps.maps"
            }

            action_words = (
                "kholo", "khol do", "open", "message",
                "msg", "bhejo", "send", "email", "mail",
                "comment", "post", "search", "dhundo"
            )

            for app_name, package_name in app_aliases.items():
                if app_name in command and any(
                    word in command for word in action_words
                ):
                    selected_app = app_name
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

                if selected_app == "whatsapp" and any(
                    word in command for word in ("message", "msg", "bhejo", "send")
                ):
                    reply = (
                        "WhatsApp khol diya hai. Abhi contact aur chat navigation "
                        "automation complete nahi hai, isliye message send nahi kiya. "
                        "Kisi ko galat message nahi bheja jayega."
                    )
                else:
                    reply = action_result.get(
                        "reply", "App launch request complete."
                    )

                self.send_json(
                    200 if action_result.get("success") else 400,
                    {
                        "assistant": "HM AI",
                        "reply": reply,
                        "action": "open_app"
                    }
                )
                return

'''
s = s[:start] + replacement + s[end:]
p.write_text(s)
print("NATURAL APP LAUNCH PATCHED")
