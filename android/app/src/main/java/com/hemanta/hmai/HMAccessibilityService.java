package com.hemanta.hmai;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;

public class HMAccessibilityService extends AccessibilityService {

    private static volatile HMAccessibilityService instance;

    public static HMAccessibilityService getInstance() {
        return instance;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        android.util.Log.i("HMAccessibility", "Accessibility connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Screen changes are received here. No screen content is uploaded.
    }

    @Override
    public void onInterrupt() {
        android.util.Log.w("HMAccessibility", "Service interrupted");
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }

    public String getVisibleText() {
        AccessibilityNodeInfo root = getRootInActiveWindow();

        if (root == null) {
            return "No active screen available.";
        }

        StringBuilder output = new StringBuilder();
        collectText(root, output, 0, new int[]{0});
        return output.toString();
    }

    private void collectText(
            AccessibilityNodeInfo node,
            StringBuilder output,
            int depth,
            int[] count) {

        if (node == null || depth > 25 || count[0] >= 150) {
            return;
        }

        count[0]++;

        CharSequence text = node.getText();
        CharSequence description = node.getContentDescription();

        if (text != null && text.length() > 0) {
            output.append(text).append('\n');
        } else if (description != null && description.length() > 0) {
            output.append(description).append('\n');
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            collectText(node.getChild(i), output, depth + 1, count);

            if (count[0] >= 150) {
                break;
            }
        }
    }

    public boolean clickText(String target) {
        if (target == null || target.trim().isEmpty()) {
            return false;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();

        if (root == null) {
            return false;
        }

        return findAndClick(root, target.trim().toLowerCase(Locale.ROOT), 0);
    }

    private boolean findAndClick(
            AccessibilityNodeInfo node,
            String target,
            int depth) {

        if (node == null || depth > 25) {
            return false;
        }

        CharSequence text = node.getText();
        CharSequence description = node.getContentDescription();

        String visible = text != null
                ? text.toString().toLowerCase(Locale.ROOT) : "";

        String contentDescription = description != null
                ? description.toString().toLowerCase(Locale.ROOT) : "";

        if (visible.equals(target) || contentDescription.equals(target)) {
            AccessibilityNodeInfo current = node;

            while (current != null) {
                if (current.isClickable()) {
                    return current.performAction(
                            AccessibilityNodeInfo.ACTION_CLICK
                    );
                }

                current = current.getParent();
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            if (findAndClick(node.getChild(i), target, depth + 1)) {
                return true;
            }
        }

        return false;
    }
}
