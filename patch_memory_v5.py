from pathlib import Path

p = Path("main.py")
s = p.read_text(encoding="utf-8")

marker = '            if message.startswith("/forget "):'

if marker not in s:
    raise SystemExit("ERROR: Forget command nahi mila. File unchanged.")

if "HM_MEMORY_V5_CONFIRMATION" in s:
    raise SystemExit("V5 already installed.")

code = '''            # HM_MEMORY_V5_CONFIRMATION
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
                reply = "\\\\n".join(str(i + 1) + ". " + str(f) for i, f in enumerate(pending)) if pending else "Koi pending fact nahi hai."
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

'''

s = s.replace(marker, code + marker, 1)
p.write_text(s, encoding="utf-8")
print("HM MEMORY V5 INSTALLED")
