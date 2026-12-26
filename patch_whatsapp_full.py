from pathlib import Path

backend = Path("android/app/src/main/python/hm_backend.py")
java = Path("android/app/src/main/java/com/hemanta/hmai/HMAccessibilityService.java")
bridge = Path("android/app/src/main/java/com/hemanta/hmai/HMDeviceBridge.java")

# 1. Add safe unique editable-field support.
j = java.read_text()
marker = "    public boolean setText(String text) {"

methods = r'''
    public boolean setTextInUniqueEditable(String text) {
        if (text == null || text.isEmpty()) return false;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        AccessibilityNodeInfo[] target = new AccessibilityNodeInfo[1];
        int[] count = new int[]{0};
        findEditableFields(root, 0, target, count);

        if (count[0] != 1 || target[0] == null) return false;

        AccessibilityNodeInfo field = target[0];
        field.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        field.performAction(AccessibilityNodeInfo.ACTION_FOCUS);

        android.os.Bundle args = new android.os.Bundle();
        args.putCharSequence(
            AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
            text
        );

        boolean changed = field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT, args
        );

        CharSequence actual = field.getText();
        return changed && actual != null && text.contentEquals(actual);
    }

    private void findEditableFields(
            AccessibilityNodeInfo node,
            int depth,
            AccessibilityNodeInfo[] target,
            int[] count) {

        if (node == null || depth > 25 || count[0] > 10) return;

        if (node.isEditable() && node.isEnabled()) {
            count[0]++;
            target[0] = node;
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            findEditableFields(node.getChild(i), depth + 1, target, count);
        }
    }

    public boolean focusedFieldContains(String expected) {
        if (expected == null) return false;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        AccessibilityNodeInfo focused = root.findFocus(
            AccessibilityNodeInfo.FOCUS_INPUT
        );

        if (focused == null || !focused.isEditable()) return false;

        CharSequence actual = focused.getText();
        return actual != null && expected.contentEquals(actual);
    }

'''

if "setTextInUniqueEditable" not in j:
    if j.count(marker) != 1:
        raise SystemExit("Java insertion point mismatch.")
    j = j.replace(marker, methods + marker, 1)

java.write_text(j)

# 2. Expose the safe methods through native bridge.
b = bridge.read_text()
marker = '                case "set_text": {'

cases = r'''
                case "set_text_unique": {
                    if (!data.optBoolean("confirm", false)) {
                        return result(false, "Explicit permission required.");
                    }

                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }

                    boolean done = service.setTextInUniqueEditable(
                        data.optString("text", "")
                    );

                    return result(done,
                        done ? "Unique editable field updated and verified."
                             : "Unique editable field nahi mila. Action stopped.");
                }

                case "verify_focused_text": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }

                    boolean matches = service.focusedFieldContains(
                        data.optString("text", "")
                    );

                    return result(matches,
                        matches ? "Focused text verified."
                                : "Focused text mismatch.");
                }

'''

if '"set_text_unique"' not in b:
    if b.count(marker) != 1:
        raise SystemExit("Bridge insertion point mismatch.")
    b = b.replace(marker, cases + marker, 1)

bridge.write_text(b)

# 3. Replace the incomplete WhatsApp parser with guarded UI automation.
s = backend.read_text()
start_marker = "            # HM_WHATSAPP_DIRECT_COMMAND_PARSER_V1"
end_marker = "            # HM_NATIVE_APP_LAUNCH_V1"

if s.count(start_marker) != 1 or s.count(end_marker) != 1:
    raise SystemExit("Backend WhatsApp block markers mismatch.")

start = s.index(start_marker)
end = s.index(end_marker, start)

workflow = r'''
            # HM_WHATSAPP_VERIFIED_WORKFLOW_V2
            # Original message is used to preserve exact message case/punctuation.
            wa_match = re.match(
                r"^(?P<recipient>.+?)\s+ko\s+"
                r"(?:whatsapp|whats\s+app)"
                r"(?:\s+(?:par|me|mein))?\s+"
                r"(?:message|msg)\s+"
                r"(?:bhejo|bhej\s+do|send\s+karo|karo)\s+"
                r"(?P<text>.+)$",
                message.strip(),
                re.IGNORECASE
            )

            if wa_match:
                recipient = wa_match.group("recipient").strip()
                draft = wa_match.group("text").strip()

                def wa_action(payload):
                    return json.loads(str(
                        BRIDGE.deviceAction(json.dumps(payload))
                    ))

                def wa_stop(reason):
                    self.send_json(200, {
                        "assistant": "HM AI",
                        "action": "whatsapp_message",
                        "success": False,
                        "reply": reason
                    })

                if not recipient or not draft:
                    wa_stop("Contact aur exact message dono zaroori hain.")
                    return

                if BRIDGE is None:
                    wa_stop("Android device bridge connected nahi hai.")
                    return

                opened = wa_action({
                    "action": "open_app",
                    "package": "com.whatsapp"
                })

                if not opened.get("success"):
                    wa_stop(opened.get("reply", "WhatsApp open nahi hua."))
                    return

                time.sleep(1.5)

                screen = wa_action({"action": "screen_text"})
                if (not screen.get("success")
                        or screen.get("package") != "com.whatsapp"):
                    wa_stop("WhatsApp screen verify nahi hui.")
                    return

                # Search control must be uniquely identifiable.
                search = wa_action({
                    "action": "click_text",
                    "target": "Search",
                    "confirm": True
                })

                if not search.get("success"):
                    wa_stop(
                        "WhatsApp khul gaya. Search icon ko ek baar manually "
                        "tap karo; uske baad command dobara do."
                    )
                    return

                time.sleep(0.6)

                typed_contact = wa_action({
                    "action": "set_text_unique",
                    "text": recipient,
                    "confirm": True
                })

                if not typed_contact.get("success"):
                    wa_stop("Contact search field verify nahi hua.")
                    return

                time.sleep(1.2)

                results = wa_action({"action": "screen_text"})
                visible = str(results.get("reply", ""))

                exact_contact = any(
                    line.strip().casefold() == recipient.casefold()
                    for line in visible.splitlines()
                )

                if (results.get("package") != "com.whatsapp"
                        or not exact_contact):
                    wa_stop(
                        "Exact contact result nahi mila. Kisi doosre contact "
                        "ko select nahi kiya."
                    )
                    return

                selected = wa_action({
                    "action": "click_text",
                    "target": recipient,
                    "confirm": True
                })

                if not selected.get("success"):
                    wa_stop(
                        "Contact ka unique result verify nahi hua. "
                        "Koi message send nahi kiya."
                    )
                    return

                time.sleep(1.0)

                chat = wa_action({"action": "screen_text"})
                chat_text = str(chat.get("reply", ""))

                header_verified = any(
                    line.strip().casefold() == recipient.casefold()
                    for line in chat_text.splitlines()
                )

                if (chat.get("package") != "com.whatsapp"
                        or not header_verified):
                    wa_stop(
                        "Opened chat ka recipient verify nahi hua. "
                        "Message nahi bheja."
                    )
                    return

                typed_message = wa_action({
                    "action": "set_text_unique",
                    "text": draft,
                    "confirm": True
                })

                if not typed_message.get("success"):
                    wa_stop("Unique message field nahi mila. Sending stopped.")
                    return

                verified = wa_action({
                    "action": "verify_focused_text",
                    "text": draft
                })

                if not verified.get("success"):
                    wa_stop("Focused message exact match nahi hua.")
                    return

                controls = wa_action({"action": "screen_controls"})
                control_text = str(controls.get("controls", ""))

                send_control = any(
                    (
                        ("text=Send" in line or "description=Send" in line)
                        and "clickable=true" in line
                    )
                    for line in control_text.splitlines()
                )

                if (controls.get("package") != "com.whatsapp"
                        or not send_control):
                    wa_stop(
                        "Exact clickable Send control verify nahi hua. "
                        "Message draft mein rahega, send nahi hoga."
                    )
                    return

                # The explicit direct-send command authorizes this exact send.
                # No second confirmation is requested.
                sent = wa_action({
                    "action": "click_text",
                    "target": "Send",
                    "confirm": True
                })

                if not sent.get("success"):
                    wa_stop("Send action fail hua. WhatsApp mein status check karo.")
                    return

                time.sleep(0.8)
                final_screen = wa_action({"action": "screen_text"})
                final_visible = str(final_screen.get("reply", ""))

                self.send_json(200, {
                    "assistant": "HM AI",
                    "action": "whatsapp_message",
                    "success": True,
                    "reply": (
                        "WhatsApp par " + recipient +
                        " ke liye Send button tap ho gaya. Delivery status "
                        "WhatsApp mein check kar lena."
                    ),
                    "screen_verified": (
                        final_screen.get("package") == "com.whatsapp"
                        and draft.casefold() in final_visible.casefold()
                    )
                })
                return

'''

s = s[:start] + workflow + s[end:]
backend.write_text(s)

print("WhatsApp guarded workflow patch applied.")
