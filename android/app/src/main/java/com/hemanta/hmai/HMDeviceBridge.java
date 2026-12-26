package com.hemanta.hmai;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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

            BatteryManager battery =
                (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

            AudioManager audio =
                (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

            output.put("battery",
                battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));

            output.put("volume_music",
                audio.getStreamVolume(AudioManager.STREAM_MUSIC));

            output.put("volume_max",
                audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));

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
                    Intent intent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(intent);
                    return result(true, "Display settings opened. Adjust brightness there.");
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

                case "screen_text": {
                    HMAccessibilityService service =
                        HMAccessibilityService.getInstance();

                    if (service == null) {
                        return result(false,
                            "Accessibility permission enable karo.");
                    }

                    JSONObject output = new JSONObject();
                    output.put("success", true);
                    output.put("reply", service.getVisibleText());
                    return output.toString();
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

                case "open_app": {
                    String packageName = data.optString("package", "").trim();

                    if (packageName.isEmpty()) {
                        return result(false, "App package name missing.");
                    }

                    Intent launch =
                        context.getPackageManager().getLaunchIntentForPackage(packageName);

                    if (launch == null) {
                        return result(false, "App is not installed or cannot be opened.");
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
