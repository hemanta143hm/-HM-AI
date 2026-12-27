package com.hemanta.hmai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Scanner;

/** HM_BACKGROUND_LISTEN_V1: user-started, always shows a notification with STOP. */
public class HMListenService extends Service {
    private static final String CHANNEL = "hm_listen";
    private static final String STOP = "com.hemanta.hmai.STOP_LISTEN";
    private static final String[] WAKE = {"hm ai", "h m ai", "एचएम", "एच एम", "hm", "h m"};

    private final Handler main = new Handler(Looper.getMainLooper());
    static volatile boolean appVisible; // HM_ONE_MIC_V1
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private String pendingToken;
    private long pendingUntil;
    private boolean stopped, busy;
    private final Runnable listen = this::listenNow;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (recognizer != null) return START_NOT_STICKY;

        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "HM AI listening",
                    NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent stop = PendingIntent.getService(this, 0,
            new Intent(this, HMListenService.class).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Notification n = b.setContentTitle("HM AI sun raha hai")
            .setContentText("Seedha boliye. Band karne ke liye: band karo")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "STOP", stop).build())
            .build();
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(42, n);
            }
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            tts.setLanguage(new Locale("hi", "IN"));
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { resume(); }
                @Override public void onError(String id) { resume(); }
            });
        });
        createRecognizer();
        schedule(500);
        return START_NOT_STICKY;
    }

    private void createRecognizer() {
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onResults(Bundle r) {
                ArrayList<String> list =
                    r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (!appVisible && list != null && !list.isEmpty()
                        && HMNotificationService.heard(HMListenService.this, list.get(0))) {
                    schedule(400);
                    return;
                }
                if (appVisible || list == null || list.isEmpty()
                        || android.os.SystemClock.elapsedRealtime() < HMNotificationService.muteUntil) schedule(400);
                else handle(list.get(0));
            }
            @Override public void onError(int error) {
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) stopSelf();
                else schedule(1200);
            }
            @Override public void onReadyForSpeech(Bundle p) {}
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float v) {}
            @Override public void onBufferReceived(byte[] d) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onPartialResults(Bundle p) {}
            @Override public void onEvent(int t, Bundle p) {}
        });
    }

    private void schedule(long ms) {
        main.removeCallbacks(listen);
        if (!stopped) main.postDelayed(listen, ms);
    }

    private void resume() {
        main.post(() -> { busy = false; schedule(500); });
    }

    private void listenNow() {
        if (stopped || busy || recognizer == null) return;
        if (appVisible) { // the app's own mic is in charge
            recognizer.cancel();
            schedule(1000);
            return;
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        recognizer.startListening(i);
    }

    private void say(String text) {
        busy = true;
        if (tts == null || tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hm")
                != TextToSpeech.SUCCESS) resume();
    }

    private void handle(String heard) {
        String t = heard.trim().toLowerCase(Locale.ROOT);

        // A pending action needs an explicit yes; anything else cancels it.
        if (pendingToken != null) {
            String token = pendingToken;
            pendingToken = null;
            boolean yes = System.currentTimeMillis() < pendingUntil
                && t.matches("(haan|han|ha|yes|हाँ|हां)( (bhejo|bhej do|karo|भेजो|भेज दो|करो))?");
            request(yes ? "/device-action/confirm" : "/device-action/cancel",
                "token", token, yes);
            return;
        }

        // Wake word is optional: strip it if said, answer everything else too.
        String command = t;
        for (String w : WAKE) {
            if (t.equals(w) || t.startsWith(w + " ")) {
                command = t.substring(w.length()).trim();
                break;
            }
        }
        if (command.isEmpty()) say("Haan, boliye");
        else if (command.equals("band karo") || command.equals("बंद करो")) stopSelf();
        else if (command.matches(".*(your name|(tumhara|aapka|tera|apna) (naam|name)|(तुम्हारा|आपका|तेरा|अपना) (नाम|नेम)).*"))
            say("Mera naam HM AI hai");
        else request("/chat", "message", command, false);
    }

    private void request(String path, String key, String value, boolean confirm) {
        busy = true;
        new Thread(() -> {
            String reply = "Server se jawab nahi mila.";
            String token = null;
            try {
                JSONObject body = new JSONObject().put(key, value);
                if (path.startsWith("/device-action")) body.put("confirm", confirm);
                HttpURLConnection c = (HttpURLConnection)
                    new URL("http://127.0.0.1:8081" + path).openConnection();
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json");
                c.setConnectTimeout(5000);
                c.setReadTimeout(90000);
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) {
                    o.write(body.toString().getBytes("UTF-8"));
                }
                InputStream in = c.getResponseCode() < 400
                    ? c.getInputStream() : c.getErrorStream();
                try (Scanner s = new Scanner(in, "UTF-8")) {
                    JSONObject r = new JSONObject(s.useDelimiter("\\A").next());
                    reply = r.optString("reply", reply);
                    if (r.optBoolean("confirmation_required")
                            && !r.optString("confirmation_token").isEmpty()) {
                        token = r.getString("confirmation_token");
                        reply = r.optString("confirmation_description", reply)
                            + ". Haan ya nahi boliye.";
                    }
                }
            } catch (Exception e) {
                reply = "HM AI server connect nahi hua.";
            }
            final String out = reply, next = token;
            main.post(() -> {
                if (stopped) return;
                pendingToken = next;
                pendingUntil = System.currentTimeMillis() + 30000;
                say(out);
            });
        }).start();
    }

    @Override
    public void onDestroy() {
        stopped = true;
        main.removeCallbacks(listen);
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
