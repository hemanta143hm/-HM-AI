package com.hemanta.hmai;

import android.Manifest;
import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telecom.TelecomManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.speech.tts.TextToSpeech;
import java.util.regex.Pattern;

// HM_ANNOUNCE_V1: speaks incoming calls and messages, never OTPs or codes
public class HMNotificationService extends NotificationListenerService {
    // both mics ignore what they hear until this time, so announcements are not commands
    static volatile long muteUntil;
    private static final Pattern SECRET = Pattern.compile(
        "otp|one.?time|verification|passcode|password|\\bpin\\b|\\bcvv\\b|\\bcode\\b|ओटीपी|"
        + "\\d(?:[ -]?\\d){3,}", Pattern.CASE_INSENSITIVE);
    private static volatile long ringingUntil;
    private static HMNotificationService self;
    private TextToSpeech tts;
    private String last = "";
    private long lastAt;

    @Override public void onCreate() {
        super.onCreate();
        tts = new TextToSpeech(this, status -> {});
        self = this;
    }

    private void speak(String say) {
        muteUntil = SystemClock.elapsedRealtime() + 1500 + say.length() * 80L;
        tts.speak(say, TextToSpeech.QUEUE_ADD, null, "hm-note");
    }

    // HM_CALL_VOICE_V1: both mics pass what they heard here first. true = handled.
    static boolean heard(Context context, String words) {
        long now = SystemClock.elapsedRealtime();
        if (self == null || now < muteUntil) return false;
        String t = words.toLowerCase().replaceAll("[.!?।]", "").trim();
        if (now < ringingUntil) {
            if (t.matches("(hn|han|haan|ha|yes|ok|हाँ|हां)( receive)?( karo| करो)?")) {
                ringingUntil = 0;
                if (Build.VERSION.SDK_INT >= 26 && context.checkSelfPermission(
                        Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
                    context.getSystemService(TelecomManager.class).acceptRingingCall();
                } else {
                    self.speak("Boss, phone permission nahi hai. Aap khud uthaiye.");
                }
                return true;
            }
            if (t.matches("(nahi|nahin|no|mat karo|नहीं|नही|मत करो)")) {
                ringingUntil = 0;
                return true;
            }
        }
        if (t.matches(".*(kis|kaun|किस|कौन).*(call|message|कॉल|मैसेज).*")
                || t.matches(".*(call|message|कॉल|मैसेज).*(batao|sunao|बताओ|सुनाओ).*")) {
            String log = self.getSharedPreferences("hm_log", MODE_PRIVATE).getString("log", "");
            self.speak(log.isEmpty() ? "Boss, koi naya call ya message nahi hai" : "Boss, " + log);
            return true;
        }
        return false;
    }

    private void remember(String line) {
        String time = new SimpleDateFormat("h:mm a", Locale.US).format(new Date());
        SharedPreferences p = getSharedPreferences("hm_log", MODE_PRIVATE);
        String[] old = p.getString("log", "").split("\n");
        StringBuilder all = new StringBuilder(time + ", " + line);
        for (int i = 0; i < old.length && i < 9; i++) all.append('\n').append(old[i]);
        p.edit().putString("log", all.toString()).apply();
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        if (getPackageName().equals(sbn.getPackageName())
                || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        boolean call = Notification.CATEGORY_CALL.equals(n.category) && n.fullScreenIntent != null;
        if (!call && !Notification.CATEGORY_MESSAGE.equals(n.category)) return;

        Bundle extras = n.extras;
        String who = String.valueOf(extras.getCharSequence(Notification.EXTRA_TITLE, "Koi"));
        String text = String.valueOf(extras.getCharSequence(Notification.EXTRA_TEXT, ""));
        String say;
        if (call) say = "Boss, " + who + " ka call aaya hai. Receive karu?";
        else if (SECRET.matcher(who + " " + text).find()) return;
        else say = "Boss, " + who + " ka message aaya hai: "
                + text.substring(0, Math.min(text.length(), 200));

        long now = SystemClock.elapsedRealtime();
        if (say.equals(last) && now - lastAt < 30000) return;
        last = say;
        lastAt = now;
        if (call) ringingUntil = now + 30000;
        remember(call ? who + " ka call" : who + " ka message: "
                + text.substring(0, Math.min(text.length(), 100)));
        speak(say);
    }

    @Override public void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
