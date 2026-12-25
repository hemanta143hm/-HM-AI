from pathlib import Path
import re

p = Path("main.py")
s = p.read_text(encoding="utf-8")

start = s.find("# HM_AUTO_MEMORY_V2")
end = s.find("\n\nclass HMHandler", start)

if start == -1 or end == -1:
    raise SystemExit("ERROR: V2 function nahi mila. File unchanged.")

new_function = r'''
# HM_AUTO_MEMORY_V3
def extract_auto_fact(message):
    patterns = [
        (r"\bmera naam\s+(.+?)\s+hai\b", "Naam"),
        (r"\bmy name is\s+(.+)", "Naam"),
        (r"\bmera favourite project\s+(.+?)\s+hai\b", "Favourite project"),
        (r"\bmy favorite project is\s+(.+)", "Favourite project"),
        (r"\bmera goal\s+(.+?)\s+hai\b", "Career goal"),
        (r"\bmy goal is\s+(.+)", "Career goal"),
        (r"\bi am studying\s+(.+)", "Education"),
        (r"\bi prefer\s+(.+)", "Preference"),
    ]

    text = message.strip()

    if re.search(r"\b(roman hindi|romanized hindi) mein jawab do\b", text, re.I):
        return "Language preference", "Romanized Hindi"

    for pattern, category in patterns:
        match = re.search(pattern, text, re.I)
        if match:
            value = re.sub(r"\s+", " ", match.group(1).strip(" .,!؟"))
            if not value or len(value) > 120:
                return None
            if value.lower() in ("hm-test", "test", "example"):
                return None
            return category, value

    return None


def update_auto_memory(memory, detected):
    if not detected:
        return

    category, value = detected
    facts = memory.setdefault("facts", [])
    prefix = category.lower() + ":"

    # Same category ka old fact replace karo
    facts = [
        fact for fact in facts
        if not str(fact).lower().startswith(prefix)
    ]

    new_fact = category + ": " + value

    # Duplicate avoid karo
    if new_fact not in facts:
        facts.append(new_fact)

    memory["facts"] = facts[-100:]
'''

s = s[:start] + new_function + s[end:]

old = '''            auto_fact = extract_auto_fact(message)
            if auto_fact:
                auto_memory = load_memory()
                saved_facts = auto_memory.setdefault("facts", [])
                if auto_fact not in saved_facts:
                    saved_facts.append(auto_fact)
                    auto_memory["facts"] = saved_facts[-100:]
                    save_memory(auto_memory)
'''

new = '''            auto_fact = extract_auto_fact(message)
            if auto_fact:
                update_auto_memory(memory := load_memory(), auto_fact)
                save_memory(memory)
'''

if old not in s:
    raise SystemExit("ERROR: Auto-save block nahi mila. File unchanged.")

s = s.replace(old, new, 1)
p.write_text(s, encoding="utf-8")
print("HM AUTO MEMORY V3 INSTALLED")
