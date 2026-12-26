from pathlib import Path

p = Path("android/app/src/main/python/hm_backend.py")
s = p.read_text()

anchor = '''            command = " ".join(command.split())

            app_aliases = {
'''

if s.count(anchor) != 1:
    raise SystemExit("Command router anchor nahi mila. Koi change nahi kiya.")

patch = r'''            command = " ".join(command.split())

            # HM_OFFLINE_DEVICE_COMMANDS_V1
            # Basic phone commands execute locally without Gemini.
            if BRIDGE is not None:

                def hm_local_action(action_data):
                    raw = BRIDGE.deviceAction(json.dumps(action_data))
                    return json.loads(str(raw))

                def hm_local_reply(reply, success=True):
                    self.send_json(200, {
                        "assistant": "HM AI",
                        "reply": reply,
                        "offline": True,
                        "success": success
                    })

                # Battery status
                if re.search(r"\b(battery|batteri|charge|charging)\b", command):
                    status = json.loads(str(BRIDGE.deviceStatus()))
                    battery = status.get("battery", {})
                    if isinstance(battery, dict):
                        percent = battery.get("percentage", "unknown")
                        charging = battery.get("status", "unknown")
                        hm_local_reply(
                            "Phone battery " + str(percent) +
                            " percent hai. Status: " + str(charging) + "."
                        )
                    else:
                        hm_local_reply("Battery status: " + str(battery))
                    return

                # Flashlight ON/OFF
                if re.search(r"\b(torch|flashlight|flash|torchlight)\b", command):
                    if re.search(r"\b(off|band|bujha|bujhao|close|stop)\b", command):
                        value = "off"
                    elif re.search(r"\b(on|chalu|jala|jalado|start)\b", command):
                        value = "on"
                    else:
                        value = None

                    if value:
                        result = hm_local_action({"action": "torch", "value": value})
                        hm_local_reply(result.get("reply", "Flashlight request complete."),
                                       result.get("success", False))
                        return

                # Wi-Fi: Android 10+ only allows opening system connectivity panel.
                if re.search(r"\b(wifi|wi fi|internet connectivity)\b", command):
                    if re.search(r"\b(on|off|chalu|band|connect|disconnect|settings|kholo|khol)\b", command):
                        result = hm_local_action({"action": "wifi", "value": "open"})
                        hm_local_reply(
                            "Android ka Internet panel khol diya hai. Wi-Fi ko wahan se ON/OFF karo.",
                            result.get("success", False)
                        )
                        return

                # Brightness percentage or increase/decrease
                if re.search(r"\b(brightness|roshni|screen light|display light)\b", command):
                    status = json.loads(str(BRIDGE.deviceStatus()))
                    current = int(status.get("brightness", 128))
                    percent_match = re.search(r"\b(\d{1,3})\s*(?:%|percent)\b", command)

                    if percent_match:
                        percent = max(1, min(100, int(percent_match.group(1))))
                        level = round(percent * 255 / 100)
                    elif re.search(r"\b(badhao|badao|increase|up|zyada|high|bright)\b", command):
                        level = min(255, current + 40)
                    elif re.search(r"\b(kam|ghatao|decrease|down|low|dim)\b", command):
                        level = max(1, current - 40)
                    else:
                        level = None

                    if level is not None:
                        result = hm_local_action({
                            "action": "brightness",
                            "value": str(level)
                        })
                        hm_local_reply(result.get("reply", "Brightness request complete."),
                                       result.get("success", False))
                        return

                # Music volume percentage or increase/decrease
                if re.search(r"\b(volume|awaz|awaaz|sound)\b", command):
                    status = json.loads(str(BRIDGE.deviceStatus()))
                    volumes = status.get("volume", [])
                    music = next(
                        (x for x in volumes if x.get("stream") == "music"),
                        None
                    )

                    if music:
                        current = int(music.get("volume", 0))
                        maximum = int(music.get("max", 15))
                        percent_match = re.search(r"\b(\d{1,3})\s*(?:%|percent)\b", command)

                        if percent_match:
                            percent = max(0, min(100, int(percent_match.group(1))))
                            level = round(maximum * percent / 100)
                        elif re.search(r"\b(badhao|badao|increase|up|zyada|high)\b", command):
                            level = min(maximum, current + max(1, round(maximum * 0.12)))
                        elif re.search(r"\b(kam|ghatao|decrease|down|low)\b", command):
                            level = max(0, current - max(1, round(maximum * 0.12)))
                        else:
                            level = None

                        if level is not None:
                            result = hm_local_action({
                                "action": "volume",
                                "value": str(level),
                                "stream": "music"
                            })
                            hm_local_reply(result.get("reply", "Volume request complete."),
                                           result.get("success", False))
                            return

            app_aliases = {
'''

s = s.replace(anchor, patch, 1)
p.write_text(s)
print("Offline device command engine added.")
