package com.hemanta.hmai;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;

public class HMAccessibilityService extends AccessibilityService {

    private static volatile HMAccessibilityService instance;

    // HM_SCREEN_VISION_V1: blocking, call from a background thread only
    public String screenshotBase64() {
        if (android.os.Build.VERSION.SDK_INT < 30) return "";
        final String[] out = {""};
        final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        takeScreenshot(android.view.Display.DEFAULT_DISPLAY,
            java.util.concurrent.Executors.newSingleThreadExecutor(),
            new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult r) {
                    try {
                        android.graphics.Bitmap hw = android.graphics.Bitmap.wrapHardwareBuffer(
                            r.getHardwareBuffer(), r.getColorSpace());
                        android.graphics.Bitmap soft =
                            hw.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
                        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                        soft.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, bytes);
                        out[0] = android.util.Base64.encodeToString(
                            bytes.toByteArray(), android.util.Base64.NO_WRAP);
                        r.getHardwareBuffer().close();
                    } finally {
                        done.countDown();
                    }
                }
                @Override public void onFailure(int code) { done.countDown(); }
            });
        try {
            done.await(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out[0];
    }

    // HM_STOP_BUTTON_V1: floating STOP while the agent works
    static volatile boolean stopPressed;
    private android.widget.Button stopButton;

    public void stopButton(boolean show) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            android.view.WindowManager wm =
                (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
            if (stopButton != null) {
                wm.removeView(stopButton);
                stopButton = null;
            }
            if (!show) return;
            stopPressed = false;
            stopButton = new android.widget.Button(this);
            stopButton.setText("HM STOP");
            stopButton.setBackgroundColor(0xFFD50000);
            stopButton.setTextColor(0xFFFFFFFF);
            stopButton.setOnClickListener(v -> stopPressed = true);
            android.view.WindowManager.LayoutParams p = new android.view.WindowManager.LayoutParams(
                -2, -2, android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT);
            p.gravity = android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL;
            wm.addView(stopButton, p);
        });
    }

    // HM_MIC_BUTTON_V1: while a video or song plays, the mic opens only on tap
    static volatile long talkUntil;
    private android.widget.Button micButton;

    public void micButton(boolean show) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            if (show == (micButton != null)) return;
            android.view.WindowManager wm =
                (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
            if (!show) {
                wm.removeView(micButton);
                micButton = null;
                return;
            }
            micButton = new android.widget.Button(this);
            micButton.setText("HM MIC");
            micButton.setBackgroundColor(0xCC00AA66);
            micButton.setTextColor(0xFFFFFFFF);
            micButton.setOnClickListener(v ->
                talkUntil = android.os.SystemClock.elapsedRealtime() + 8000);
            android.view.WindowManager.LayoutParams p = new android.view.WindowManager.LayoutParams(
                -2, -2, android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT);
            p.gravity = android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL;
            wm.addView(micButton, p);
        });
    }

    public static HMAccessibilityService getInstance() {
        return instance;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        android.util.Log.i("HMAccessibility", "Accessibility connected");
        String activePackage = getActivePackageName();
        if (activePackage != null && !activePackage.isEmpty()) {
            updateFloatingAvatar(activePackage);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null ||
                event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }

        CharSequence packageName = event.getPackageName();
        if (packageName == null) return;

        updateFloatingAvatar(packageName.toString());
    }

    private void updateFloatingAvatar(String packageName) {
        try {
            android.content.Intent intent =
                new android.content.Intent(this, HMFloatingService.class);

            intent.setAction(HMFloatingService.ACTION_UPDATE);
            intent.putExtra(HMFloatingService.EXTRA_PACKAGE, packageName);

            if (android.os.Build.VERSION.SDK_INT >= 26) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
        } catch (Exception e) {
            android.util.Log.e(
                "HMAccessibility",
                "Floating avatar update failed",
                e
            );
        }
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

    public String getActivePackageName() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) return "";
        return root.getPackageName().toString();
    }

    public String getVisibleText() {
        AccessibilityNodeInfo root = getRootInActiveWindow();

        if (root == null) {
            return "No active screen available.";
        }

        StringBuilder output = new StringBuilder();
        output.append("ACTIVE_PACKAGE: ")
              .append(root.getPackageName() == null ? "" : root.getPackageName())
              .append('\n');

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

    public String getScreenControls() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "No active screen.";

        StringBuilder output = new StringBuilder();
        collectControls(root, output, 0, new int[]{0});
        return output.toString();
    }

    private void collectControls(
            AccessibilityNodeInfo node,
            StringBuilder output,
            int depth,
            int[] count) {

        if (node == null || depth > 25 || count[0] >= 150) return;

        count[0]++;

        CharSequence text = node.getText();
        CharSequence desc = node.getContentDescription();

        if (node.isClickable() || node.isEditable() || node.isFocusable()) {
            output.append("text=")
                .append(text == null ? "" : text)
                .append(" | description=")
                .append(desc == null ? "" : desc)
                .append(" | clickable=").append(node.isClickable())
                .append(" | editable=").append(node.isEditable())
                .append(" | focused=").append(node.isFocused())
                .append(" | class=").append(node.getClassName())
                .append('\n');
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            collectControls(node.getChild(i), output, depth + 1, count);
        }
    }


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

    public boolean setText(String text) {
        if (text == null || text.isEmpty()) return false;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        AccessibilityNodeInfo focused = root.findFocus(
            AccessibilityNodeInfo.FOCUS_INPUT
        );

        if (focused == null || !focused.isEditable() || !focused.isEnabled()) {
            return false;
        }

        android.os.Bundle args = new android.os.Bundle();
        args.putCharSequence(
            AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
            text
        );

        return focused.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT, args
        );
    }

    public boolean clickText(String target) {
        if (target == null || target.trim().isEmpty()) {
            return false;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();

        if (root == null) {
            return false;
        }

        String normalized = target.trim().toLowerCase(Locale.ROOT);
        int matches = countExactMatches(root, normalized, 0, new int[]{0});

        if (matches == 0) {
            return clickContains(root, normalized, 0); // HM_PARTIAL_CLICK_V1
        }

        if (matches != 1) {
            android.util.Log.w(
                "HMAccessibility",
                "Click blocked: expected one exact match, found " + matches
            );
            return false;
        }

        return findAndClick(root, normalized, 0);
    }

    /** First control whose text or description contains the words (video titles). */
    private boolean clickContains(AccessibilityNodeInfo node, String target, int depth) {
        if (node == null || depth > 30 || target.length() < 4) return false;
        String label = (node.getText() + " " + node.getContentDescription())
            .toLowerCase(Locale.ROOT);
        if (!node.isEditable() && label.contains(target)) {
            for (AccessibilityNodeInfo n = node; n != null; n = n.getParent()) {
                if (n.isClickable()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            if (clickContains(node.getChild(i), target, depth + 1)) return true;
        }
        return false;
    }

    /** Taps a search/chat result, ignoring the input box that holds the same text. */
    public boolean clickResult(String target) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || target == null || target.trim().isEmpty()) return false;
        java.util.List<AccessibilityNodeInfo> found = new java.util.ArrayList<>();
        collectResults(root, target.trim(), 0, found);
        if (found.size() != 1) return false;
        for (AccessibilityNodeInfo n = found.get(0); n != null; n = n.getParent()) {
            if (n.isClickable()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        return false;
    }

    private void collectResults(AccessibilityNodeInfo node, String target, int depth,
            java.util.List<AccessibilityNodeInfo> found) {
        if (node == null || depth > 25) return;
        CharSequence text = node.getText();
        if (!node.isEditable() && text != null
                && text.toString().trim().equalsIgnoreCase(target)) {
            found.add(node);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectResults(node.getChild(i), target, depth + 1, found);
        }
    }

    /** Taps the search button or bar even when its label differs between app versions. */
    public boolean clickSearch() {
        return tapSearch(getRootInActiveWindow(), 0);
    }

    private boolean tapSearch(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 25) return false;
        String hint = (String.valueOf(node.getText()) + " "
            + node.getContentDescription() + " " + node.getViewIdResourceName())
            .toLowerCase(java.util.Locale.ROOT);
        if (hint.contains("search")) {
            for (AccessibilityNodeInfo n = node; n != null; n = n.getParent()) {
                if (n.isClickable()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            if (tapSearch(node.getChild(i), depth + 1)) return true;
        }
        return false;
    }

    private int countExactMatches(
            AccessibilityNodeInfo node,
            String target,
            int depth,
            int[] count) {

        if (node == null || depth > 25 || count[0] >= 150) return 0;

        int matches = 0;
        CharSequence text = node.getText();
        CharSequence description = node.getContentDescription();

        String visible = text == null ? "" :
            text.toString().toLowerCase(Locale.ROOT);
        String contentDescription = description == null ? "" :
            description.toString().toLowerCase(Locale.ROOT);

        if (visible.equals(target) || contentDescription.equals(target)) {
            matches++;
        }

        count[0]++;
        for (int i = 0; i < node.getChildCount(); i++) {
            matches += countExactMatches(
                node.getChild(i), target, depth + 1, count
            );
        }
        return matches;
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


    public boolean swipeScreen(String direction) {
        android.util.DisplayMetrics metrics =
            getResources().getDisplayMetrics();

        float width = metrics.widthPixels;
        float height = metrics.heightPixels;
        float x1 = width / 2f;
        float y1 = height / 2f;
        float x2 = x1;
        float y2 = y1;

        switch (direction.toLowerCase(Locale.ROOT)) {
            case "left":
                x1 = width * 0.80f;
                x2 = width * 0.20f;
                break;
            case "right":
                x1 = width * 0.20f;
                x2 = width * 0.80f;
                break;
            case "up":
                y1 = height * 0.80f;
                y2 = height * 0.20f;
                break;
            case "down":
                y1 = height * 0.20f;
                y2 = height * 0.80f;
                break;
            default:
                return false;
        }

        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);

        android.accessibilityservice.GestureDescription gesture =
            new android.accessibilityservice.GestureDescription.Builder()
                .addStroke(
                    new android.accessibilityservice.GestureDescription.StrokeDescription(
                        path, 0, 350
                    )
                )
                .build();

        return dispatchGesture(gesture, null, null);
    }

    public boolean performBack() {
        return performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public boolean performHome() {
        return performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public boolean scrollScreen(boolean forward) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        return scrollNode(root, forward, 0);
    }

    private boolean scrollNode(
            AccessibilityNodeInfo node,
            boolean forward,
            int depth) {

        if (node == null || depth > 25) return false;

        if (node.isScrollable() && node.isEnabled()) {
            int action = forward
                ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;

            if (node.performAction(action)) return true;
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            if (scrollNode(node.getChild(i), forward, depth + 1)) {
                return true;
            }
        }

        return false;
    }

}
