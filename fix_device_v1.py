from pathlib import Path

p = Path("android/app/src/main/java/com/hemanta/hmai/HMDeviceBridge.java")
s = p.read_text()

if 'import android.content.IntentFilter;' not in s:
    s = s.replace(
        'import android.content.Intent;',
        'import android.content.Intent;\nimport android.content.IntentFilter;'
    )

start = s.index('    public String deviceStatus() {')
end = s.index('\n    public String deviceAction(String requestJson) {', start)

method = r'''    public String deviceStatus() {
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
'''
s = s[:start] + method + s[end:]

old = '''                case "brightness": {
                    Intent intent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(intent);
                    return result(true, "Display settings opened. Adjust brightness there.");
                }
'''
new = '''                case "brightness": {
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
'''
if old not in s:
    raise SystemExit("Brightness block nahi mila. Koi file change nahi ki.")

s = s.replace(old, new, 1)
p.write_text(s)
print("Android bridge patched.")
