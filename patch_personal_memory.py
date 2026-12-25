from pathlib import Path

p = Path("main.py")
s = p.read_text(encoding="utf-8")

marker = '''            if not message:
                self.send_json(400, {"reply": "Please type a message."})
                return
'''

addition = '''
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
                reply = "\\\\n".join(
                    str(i + 1) + ". " + str(fact)
                    for i, fact in enumerate(facts)
                ) if facts else "Abhi koi personal fact save nahi hai."
                self.send_json(200, {"assistant": "HM AI", "reply": reply})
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
'''

if marker not in s:
    raise SystemExit("ERROR: Message validation section nahi mila.")

if "Explicit personal memory commands" not in s:
    s = s.replace(marker, marker + addition, 1)

p.write_text(s, encoding="utf-8")
print("PERSONAL MEMORY COMMANDS ADDED")
