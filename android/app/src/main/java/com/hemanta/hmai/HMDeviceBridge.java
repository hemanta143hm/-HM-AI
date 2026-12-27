package com.hemanta.hmai;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

public class HMDeviceBridge {

    private final Context context;

    public HMDeviceBridge(Context context) {
        this.context = context.getApplicationContext();
    }

    private String result(boolean success, String message) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("success", success);
            obj.put("reply", message);
            return obj.toString();
        } catch (Exception e) {
            return "{\"success\":false,\"reply\":\"Response error\"}";
        }
    }

    public String deviceStatus() {
        try {
            JSONObject output = new JSONObject();
            BatteryManager battery = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

            int percent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            Intent batteryIntent = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

            JSONObject batteryInfo = new JSONObject();
            batteryInfo.put("percentage", percent);

            if (batteryIntent != null) {
                int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int plugged = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                int temp = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);

                batteryInfo.put("status",
                    status == BatteryManager.BATTERY_STATUS_CHARGING ? "Charging" :
                    status == BatteryManager.BATTERY_STATUS_FULL ? "Full" : "Not charging");
                batteryInfo.put("plugged", plugged == 0 ? "No" : "Yes");
                batteryInfo.put("temperature", temp < 0 ? "N/A" : (temp / 10.0) + " C");
            }

            output.put("battery", batteryInfo);

            org.json.JSONArray volumes = new org.json.JSONArray();
            JSONObject music = new JSONObject();
            music.put("stream", "music");
            music.put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC));
            music.put("max", audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            volumes.put(music);

            output.put("volume", volumes);
            output.put("brightness", Settings.System.getInt(
                context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128));
            output.put("assistant", "HM AI");
            output.put("success", true);

            return output.toString();
        } catch (Exception e) {
            return result(false, "Device status error: " + e.getMessage());
        }
    }

    public String deviceAction(String requestJson) {
        try {
            JSONObject data = new JSONObject(requestJson);

            String action = data.optString("action", "").toLowerCase();
            String value = data.optString("value", "");

            switch (action) {

                case "torch": {
                    if (context.checkSelfPermission(Manifest.permission.CAMERA)
                            != PackageManager.PERMISSION_GRANTED) {
                        return result(false, "Camera permission required.");
                    }

                    CameraManager camera =
                        (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);

                    String selectedCamera = null;

                    for (String id : camera.getCameraIdList()) {
                        if (camera.getCameraCharacteristics(id)
                                .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)
                                == Boolean.TRUE) {
                            selectedCamera = id;
                            break;
                        }
                    }

                    if (selectedCamera == null) {
                        return result(false, "Flashlight not available.");
                    }

                    if (!value.equals("on") && !value.equals("off")) {
                        return result(false, "Value must be on or off.");
                    }

                    camera.setTorchMode(selectedCamera, value.equals("on"));
                    return result(true, "Flashlight " + value);
                }

                case "volume": {
                    AudioManager audio =
                        (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

                    int level = data.getInt("value");
                    String stream = data.optString("stream", "music");

                    int streamType;

                    switch (stream) {
                        case "alarm":
                            streamType = AudioManager.STREAM_ALARM;
                            break;
                        case "notification":
                            streamType = AudioManager.STREAM_NOTIFICATION;
                            break;
                        case "ring":
                            streamType = AudioManager.STREAM_RING;
                            break;
                        case "system":
                            streamType = AudioManager.STREAM_SYSTEM;
                            break;
                        case "call":
                            streamType = AudioManager.STREAM_VOICE_CALL;
                            break;
                        default:
                            streamType = AudioManager.STREAM_MUSIC;
                    }

                    int max = audio.getStreamMaxVolume(streamType);

                    if (level < 0 || level > max) {
                        return result(false, "Volume level must be between 0 and " + max);
                    }

                    audio.setStreamVolume(streamType, level, 0);
                    return result(true, "Volume updated to " + level);
                }

                case "brightness": {
                    if (!Settings.System.canWrite(context)) {
                        Intent permissionIntent = new Intent(
                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            android.net.Uri.parse("package:" + context.getPackageName())
                        );
                        permissionIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        context.startActivity(permissionIntent);
                        return result(false,
                            "HM AI ko Modify system settings permission do, phir brightness command dobara bolo.");
                    }

                    int level = Integer.parseInt(value);
                    level = Math.max(1, Math.min(255, level));

                    boolean changed = Settings.System.putInt(
                        context.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS,
                        level
                    );

                    return result(changed,
                        changed ? "Screen brightness " + level + " / 255 set ho gayi."
                                : "Brightness update nahi ho payi.");
                }

                case "wifi": {
                    Intent intent;

                    if (Build.VERSION.SDK_INT >= 29) {
                        intent = new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY);
                    } else {
                        intent = new Intent(Settings.ACTION_WIFI_SETTINGS);
                    }

                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(intent);
                    return result(true, "Internet connectivity settings opened.");
                }

                case "notification": {
                    NotificationManager manager =
                        (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

                    if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) {
                        return result(false, "HM AI notifications are disabled in Android settings.");
                    }

                    String channelId = "hm_ai_user_notifications";

                    if (Build.VERSION.SDK_INT >= 26) {
                        NotificationChannel channel = new NotificationChannel(
                            channelId,
                            "HM AI Notifications",
                            NotificationManager.IMPORTANCE_DEFAULT
                        );
                        manager.createNotificationChannel(channel);
                    }

                    String title = data.optString("title", "HM AI");
                    String message = data.optString("message", "");

                    if (message.trim().isEmpty()) {
                        return result(false, "Notification message is empty.");
                    }

                    Notification.Builder builder;

                    if (Build.VERSION.SDK_INT >= 26) {
                        builder = new Notification.Builder(context, channelId);
                    } else {
                        builder = new Notification.Builder(context);
                    }

                    Notification notification = builder
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(title)
                        .setContentText(message)
                        .setAutoCancel(true)
                        .build();

                    manager.notify(7100, notification);
                    return result(true, "Notification created.");
                }

                case "clipboard_read": {
                    ClipboardManager clipboard =
                        (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);

                    if (!clipboard.hasPrimaryClip()) {
                        return result(true, "Clipboard is empty.");
                    }

                    ClipData clip = clipboard.getPrimaryClip();
                    CharSequence text = clip.getItemAt(0).coerceToText(context);

                    JSONObject output = new JSONObject();
                    output.put("success", true);
                    output.put("reply", text == null ? "" : text.toString());
                    return output.toString();
                }

                case "clipboard_write": {
                    String message = data.optString("message", "");

                    ClipboardManager clipboard =
                        (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);

                    clipboard.setPrimaryClip(
                        ClipData.newPlainText("HM AI", message)
                    );

                    return result(true, "Clipboard updated.");
                }

                case "stop_button": {
                    HMAccessibilityService s = HMAccessibilityService.getInstance();
                    if (s == null) return result(false, "Accessibility permission enable karo.");
                    if ("check".equals(value)) {
                        return result(HMAccessibilityService.stopPressed, "");
                    }
                    s.stopButton("show".equals(value));
                    return result(true, "");
                }

                case "screenshot": {
                    HMAccessibilityService shooter = HMAccessibilityService.getInstance();
                    String image = shooter == null ? "" : shooter.screenshotBase64();
                    if (image.isEmpty()) {
                        return result(false, "Screen nahi dekh paya. Accessibility OFF karke ON karo.");
                    }
                    return result(true, image);
                }

                case "screen_text": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false,
                            "Accessibility permission enable karo.");
                    }

                    JSONObject output = new JSONObject();
                    output.put("success", true);
                    output.put("package", service.getActivePackageName());
                    output.put("reply", service.getVisibleText());
                    return output.toString();
                }

                case "screen_controls": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false,
                            "Accessibility permission enable karo.");
                    }

                    JSONObject output = new JSONObject();
                    output.put("success", true);
                    output.put("package", service.getActivePackageName());
                    output.put("controls", service.getScreenControls());
                    return output.toString();
                }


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

                case "set_text": {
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

                case "youtube_search": {
                    HMAccessibilityService s = HMAccessibilityService.getInstance();
                    if (s == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }
                    android.content.Intent i = new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, android.net.Uri.parse(
                        "https://www.youtube.com/results?search_query="
                        + android.net.Uri.encode(data.optString("text", ""))));
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    s.startActivity(i);
                    return result(true, "YouTube par search kar diya.");
                }

                case "status": {
                    final String note = data.optString("text", "");
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        HMAccessibilityService s = HMAccessibilityService.getInstance();
                        if (s != null) {
                            android.widget.Toast.makeText(s, "HM AI: " + note,
                                android.widget.Toast.LENGTH_SHORT).show();
                        }
                    });
                    return result(true, "ok");
                }

                case "click_search": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();
                    boolean ok = service != null && service.clickSearch();
                    return result(ok, ok ? "Search opened." : "Search button nahi mila.");
                }

                case "click_result": {
                    if (!data.optBoolean("confirm", false)) {
                        return result(false, "Explicit permission required.");
                    }
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();
                    if (service == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }
                    boolean tapped = service.clickResult(data.optString("target", ""));
                    return result(tapped, tapped ? "Contact opened."
                        : "Ek exact contact result nahi mila.");
                }

                case "click_text": {
                    if (!data.optBoolean("confirm", false)) {
                        return result(false,
                            "Screen click ke liye user confirmation required.");
                    }

                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false,
                            "Accessibility permission enable karo.");
                    }

                    String target = data.optString("target", "");
                    boolean clicked = service.clickText(target);

                    return result(clicked,
                        clicked ? "Selected screen control clicked."
                                : "Matching clickable control nahi mila.");
                }

                case "swipe": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }

                    String direction = data.optString("direction", "");
                    boolean done = service.swipeScreen(direction);

                    return result(done,
                        done ? "Swipe gesture dispatched."
                             : "Swipe gesture failed.");
                }

                case "navigate_back": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }

                    boolean done = service.performBack();
                    return result(done, done ? "Back action completed."
                                             : "Back action failed.");
                }

                case "navigate_home": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }

                    boolean done = service.performHome();
                    return result(done, done ? "Home action completed."
                                             : "Home action failed.");
                }

                case "scroll": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false, "Accessibility permission enable karo.");
                    }

                    String direction = data.optString("direction", "down");
                    boolean forward = direction.equalsIgnoreCase("down");

                    boolean done = service.scrollScreen(forward);
                    return result(done, done ? "Screen scrolled."
                                             : "Scrollable area nahi mila.");
                }

                case "media": {
                    int key = "next".equals(value) ? 87 : "previous".equals(value) ? 88 : 85;
                    android.media.AudioManager am = (android.media.AudioManager)
                        context.getSystemService(Context.AUDIO_SERVICE);
                    am.dispatchMediaKeyEvent(new android.view.KeyEvent(0, key));
                    am.dispatchMediaKeyEvent(new android.view.KeyEvent(1, key));
                    return result(true, "Media button dab gaya.");
                }

                case "open_url": {
                    if (!value.startsWith("https://")) {
                        return result(false, "Sirf https link.");
                    }
                    context.startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse(value))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return result(true, "Link khul gaya.");
                }

                case "open_app": {
                    String packageName = data.optString("package", "").trim();
                    String appName = data.optString("app_name", "").trim();

                    Intent launch = null;

                    if (!packageName.isEmpty()) {
                        launch = context.getPackageManager()
                            .getLaunchIntentForPackage(packageName);
                    } else if (!appName.isEmpty()) {
                        Intent query = new Intent(Intent.ACTION_MAIN);
                        query.addCategory(Intent.CATEGORY_LAUNCHER);

                        java.util.List<android.content.pm.ResolveInfo> apps =
                            context.getPackageManager().queryIntentActivities(query, 0);

                        String wanted = appName.toLowerCase(java.util.Locale.ROOT);
                        android.content.pm.ResolveInfo exact = null;
                        java.util.List<android.content.pm.ResolveInfo> matches =
                            new java.util.ArrayList<>();

                        for (android.content.pm.ResolveInfo info : apps) {
                            String label = info.loadLabel(
                                context.getPackageManager()
                            ).toString().toLowerCase(java.util.Locale.ROOT);

                            if (label.equals(wanted)) {
                                exact = info;
                                break;
                            }

                            if (label.contains(wanted)) {
                                matches.add(info);
                            }
                        }

                        android.content.pm.ResolveInfo chosen = exact;

                        if (chosen == null && matches.size() == 1) {
                            chosen = matches.get(0);
                        }

                        if (chosen == null) {
                            return result(false, matches.size() > 1
                                ? "Is naam ke multiple apps mile. Exact app name bolo."
                                : "Installed app nahi mila: " + appName);
                        }

                        android.content.pm.ActivityInfo activity =
                            chosen.activityInfo;

                        launch = new Intent(Intent.ACTION_MAIN);
                        launch.addCategory(Intent.CATEGORY_LAUNCHER);
                        launch.setClassName(
                            activity.packageName,
                            activity.name
                        );
                    }

                    if (launch == null) {
                        return result(false,
                            "App installed nahi hai ya launch nahi ho sakta.");
                    }

                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(launch);

                    return result(true, "App opened.");
                }

                default:
                    return result(false, "Unsupported Android action: " + action);
            }

        } catch (SecurityException e) {
            return result(false, "Android permission required: " + e.getMessage());
        } catch (Exception e) {
            return result(false, "Device action error: " + e.getMessage());
        }
    }
}
