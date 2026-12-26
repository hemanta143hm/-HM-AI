from pathlib import Path

# 1. Accessibility text-entry support
p = Path("android/app/src/main/java/com/hemanta/hmai/HMAccessibilityService.java")
s = p.read_text()

if "public boolean setText(" not in s:
    anchor = "    public boolean clickText(String target) {"
    method = '''    public boolean setText(String text) {
        if (text == null) return false;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        AccessibilityNodeInfo focused = root.findFocus(
            AccessibilityNodeInfo.FOCUS_INPUT
        );

        if (focused != null && focused.isEditable()) {
            android.os.Bundle args = new android.os.Bundle();
            args.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                text
            );
            return focused.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT, args
            );
        }

        return findEditableAndSetText(root, text, 0);
    }

    private boolean findEditableAndSetText(
            AccessibilityNodeInfo node, String text, int depth) {
        if (node == null || depth > 25) return false;

        if (node.isEditable() && node.isEnabled()) {
            android.os.Bundle args = new android.os.Bundle();
            args.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                text
            );
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                return true;
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            if (findEditableAndSetText(node.getChild(i), text, depth + 1)) {
                return true;
            }
        }
        return false;
    }

'''
    if s.count(anchor) != 1:
        raise SystemExit("Accessibility insertion point missing.")
    s = s.replace(anchor, method + anchor, 1)
    p.write_text(s)

# 2. Add guarded set_text action to Android bridge
p = Path("android/app/src/main/java/com/hemanta/hmai/HMDeviceBridge.java")
s = p.read_text()

if 'case "set_text":' not in s:
    anchor = '                case "click_text": {'
    case = '''                case "set_text": {
                    if (!data.optBoolean("confirm", false)) {
                        return result(false,
                            "Text entry requires explicit user confirmation.");
                    }

                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false,
                            "Accessibility permission enable karo.");
                    }

                    String text = data.optString("text", "");
                    boolean typed = service.setText(text);

                    return result(typed,
                        typed ? "Text entered in the focused field."
                              : "Editable text field nahi mila ya text enter nahi hua.");
                }

'''
    if s.count(anchor) != 1:
        raise SystemExit("Device action insertion point missing.")
    s = s.replace(anchor, case + anchor, 1)
    p.write_text(s)

# 3. Allow backend startup without Gemini API key
p = Path("android/app/src/main/python/hm_backend.py")
s = p.read_text()

old = '''    API_KEY = str(api_key).strip()
    BRIDGE = device_bridge
    if not API_KEY:
        raise ValueError("Gemini API key missing")
'''
new = '''    API_KEY = str(api_key or "").strip()
    BRIDGE = device_bridge
'''
if old in s:
    s = s.replace(old, new, 1)
elif new not in s:
    raise SystemExit("Backend startup API-key block not found.")

# 4. Prevent Gemini network call when no key is configured
anchor = '''            payload = json.dumps({
                "systemInstruction": {
'''
guard = '''            if not API_KEY:
                self.send_json(200, {
                    "assistant": "HM AI",
                    "reply": "Abhi offline mode active hai. Battery, flashlight, volume, brightness aur supported phone commands available hain. Normal AI conversation ke liye Gemini API key configure karni hogi.",
                    "offline": True
                })
                return

            payload = json.dumps({
                "systemInstruction": {
'''
if "Abhi offline mode active hai." not in s:
    if s.count(anchor) != 1:
        raise SystemExit("Gemini payload insertion point missing.")
    s = s.replace(anchor, guard, 1)

p.write_text(s)
print("Offline startup and guarded text-entry support added.")
