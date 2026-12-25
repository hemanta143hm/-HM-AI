from pathlib import Path

p = Path("main.py")
s = p.read_text(encoding="utf-8")

start = s.find("# HM_AUTO_MEMORY_V3")
end = s.find("\n\nclass HMHandler", start)

if start == -1 or end == -1:
    raise SystemExit("V3 function nahi mila. File unchanged.")

new_function = r'''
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
        (r"\bmain\s+(.+?)\s+banana chahta hoon\b", "Career goal"),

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
'''

s = s[:start] + new_function + s[end:]

old = '''            auto_fact = extract_auto_fact(message)
            if auto_fact:
                update_auto_memory(memory := load_memory(), auto_fact)
                save_memory(memory)
'''

new = '''            auto_fact = extract_auto_fact(message)
            if auto_fact:
                auto_memory = load_memory()
                update_auto_memory(auto_memory, auto_fact)
                save_memory(auto_memory)
'''

if old not in s:
    raise SystemExit("V3 auto-save block nahi mila. File unchanged.")

s = s.replace(old, new, 1)
p.write_text(s, encoding="utf-8")
print("HM AUTO MEMORY V4 INSTALLED")
