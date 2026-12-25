from pathlib import Path
import re

p = Path("main.py")
s = p.read_text(encoding="utf-8")

if "HM_AUTO_MEMORY_V2" in s:
    raise SystemExit("Automatic Memory V2 already installed.")

marker = "class HMHandler(SimpleHTTPRequestHandler):"

function = r'''
# HM_AUTO_MEMORY_V2
def extract_auto_fact(message):
    patterns = [
        (r"\bmera naam\s+(.+?)\s+hai\b", "Naam"),
        (r"\bmy name is\s+(.+)", "Name"),
        (r"\bmera favourite project\s+(.+?)\s+hai\b", "Favourite project"),
        (r"\bmy favorite project is\s+(.+)", "Favourite project"),
        (r"\bmera goal\s+(.+?)\s+hai\b", "Career goal"),
        (r"\bmy goal is\s+(.+)", "Career goal"),
        (r"\bmain\s+(.+?)\s+ka student hoon\b", "Education"),
        (r"\bi am studying\s+(.+)", "Education"),
        (r"\bi prefer\s+(.+)", "Preference"),
    ]

    text = message.strip()

    # Explicitly supported language preference
    if re.search(r"\b(roman hindi|romanized hindi) mein jawab do\b", text, re.I):
        return "Language preference: Romanized Hindi"

    for pattern, category in patterns:
        match = re.search(pattern, text, re.I)
        if match:
            value = match.group(1).strip(" .,!؟")
            value = re.sub(r"\s+", " ", value)

            if not value or len(value) > 120:
                return None

            # Avoid saving test/example identities
            if value.lower() in ("hm-test", "test", "example"):
                return None

            return category + ": " + value

    return None


'''

if marker not in s:
    raise SystemExit("Handler marker nahi mila. File unchanged.")

s = s.replace(marker, function + marker, 1)

target = '''            memory = load_memory()
            history = memory.get("history", [])[-20:]'''

replacement = '''            # Automatically save only clear, supported, non-sensitive facts
            auto_fact = extract_auto_fact(message)
            if auto_fact:
                auto_memory = load_memory()
                saved_facts = auto_memory.setdefault("facts", [])
                if auto_fact not in saved_facts:
                    saved_facts.append(auto_fact)
                    auto_memory["facts"] = saved_facts[-100:]
                    save_memory(auto_memory)

            memory = load_memory()
            history = memory.get("history", [])[-20:]'''

if target not in s:
    raise SystemExit("Memory insertion point nahi mila. File unchanged.")

s = s.replace(target, replacement, 1)

s = s.replace(
    '"Saved user facts: "',
    '"Save only clear supported facts automatically; never claim a fact was saved unless it appears in saved user facts. Saved user facts: "',
    1
)

p.write_text(s, encoding="utf-8")
print("HM AUTO MEMORY V2 INSTALLED")
