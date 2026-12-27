package com.hemanta.hmai;

import android.Manifest;
import android.app.Activity;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import java.util.Locale;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.PermissionRequest;

import androidx.webkit.WebViewAssetLoader;

public class MainActivity extends Activity {

    private WebView webView;
    private WebViewAssetLoader assetLoader;
private TextToSpeech hmTts;
private volatile boolean hmTtsReady = false;
private volatile String hmPendingSpeech;
private volatile String hmPendingLanguage;
    // HM_NATIVE_SPEECH_INPUT_FIX_V1
    private SpeechRecognizer hmSpeechRecognizer;
    private final Handler hmSpeechHandler = new Handler(Looper.getMainLooper());
    private volatile boolean hmListeningRequested = false;
    private String hmRecognitionLanguage = "hi-IN";
    private boolean hmSpeechRestartQueued = false;


    private static final int PERMISSION_REQUEST = 101;
    private static final int OVERLAY_REQUEST = 102;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        initializeNativeVoice();

        boolean setupDone = getSharedPreferences(
            "hm_ai_settings", MODE_PRIVATE
        ).getBoolean("permission_setup_done", false);

        if (setupDone) {
            openHM();
        } else {
            showPermissionSetup();
        }
    }

    private boolean hasBasicPermissions() {
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;

        boolean camera = checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;

        boolean notification = Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;

        return mic && camera && notification;
    }

    private void showPermissionSetup() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(36, 50, 36, 50);

        TextView title = new TextView(this);
        title.setText("WELCOME TO HM AI");
        title.setTextSize(27);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, 20);

        TextView description = new TextView(this);
        description.setText(
            "Allow permissions for voice, camera and notifications. " +
            "You can deny any permission and continue using other features."
        );
        description.setTextSize(16);
        description.setGravity(Gravity.CENTER);
        description.setPadding(0, 0, 0, 30);

        Button allow = new Button(this);
        allow.setText("ALLOW ALL PERMISSIONS");

        Button accessibility = new Button(this);
        accessibility.setText("ENABLE HM AI ACCESSIBILITY");
        accessibility.setOnClickListener(v ->
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        );

        Button skip = new Button(this);
        skip.setText("CONTINUE WITHOUT ALLOWING");

        layout.addView(title);
        layout.addView(description);
        layout.addView(allow);
        layout.addView(accessibility);
        layout.addView(skip);

        setContentView(layout);

        allow.setOnClickListener(v -> requestAllPermissions());
        skip.setOnClickListener(v -> showOverlaySetup());
    }

    private void requestAllPermissions() {
        java.util.ArrayList<String> permissions =
                new java.util.ArrayList<>();

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.RECORD_AUDIO);
        }

        if (checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.CAMERA);
        }

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (permissions.isEmpty()) {
            showOverlaySetup();
        } else {
            requestPermissions(
                permissions.toArray(new String[0]),
                PERMISSION_REQUEST
            );
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        );

        if (requestCode == PERMISSION_REQUEST) {
            showOverlaySetup();
        }
    }

    private void showOverlaySetup() {
        if (Build.VERSION.SDK_INT >= 23 &&
                !Settings.canDrawOverlays(this)) {

            new AlertDialog.Builder(this)
                .setTitle("Floating HM AI Avatar")
                .setMessage(
                    "Allow display over other apps if you want " +
                    "the floating HM AI avatar. This permission is optional."
                )
                .setPositiveButton("OPEN SETTINGS", (dialog, which) -> {
                    Intent intent = new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())
                    );
                    startActivityForResult(intent, OVERLAY_REQUEST);
                })
                .setNegativeButton("NOT NOW",
                    (dialog, which) -> openHM())
                .show();

        } else {
            openHM();
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == OVERLAY_REQUEST) {
            openHM();
        }
    }

    private void openHM() {
        getSharedPreferences("hm_ai_settings", MODE_PRIVATE)
            .edit()
            .putBoolean("permission_setup_done", true)
            .apply();

        String savedKey = "";

        try {
            savedKey = HMKeyStore.get(this);
        } catch (Exception e) {
            Toast.makeText(this,
                "Secure storage error: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }

        if (savedKey == null || savedKey.trim().isEmpty()) {
            showApiKeyDialog();
        } else {
            startBackendAndWait();
        }
    }

    private void showApiKeyDialog() {
        EditText input = new EditText(this);
        input.setHint("Enter Gemini API key");
        input.setSingleLine(true);
        input.setInputType(129);

        new AlertDialog.Builder(this)
            .setTitle("Connect HM AI")
            .setMessage("Enter your Gemini API key. It will be stored encrypted on this device.")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("SAVE AND START", (dialog, which) -> {
                String key = input.getText().toString().trim();

                try {
                    HMKeyStore.save(this, key);
                    startBackendAndWait();
                } catch (Exception e) {
                    Toast.makeText(this,
                        "Key save failed: " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
                    showApiKeyDialog();
                }
            })
            .setNegativeButton("USE OFFLINE MODE", (dialog, which) -> {
                startBackendAndWait();
            })
            .show();
    }

    private void startBackendAndWait() {
        TextView loading = new TextView(this);
        loading.setText("HM AI is starting its internal backend...");
        loading.setTextSize(18);
        loading.setGravity(Gravity.CENTER);
        setContentView(loading);

        try {
            Intent serviceIntent = new Intent(this, HMBackendService.class);

            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception e) {
            Toast.makeText(this,
                "Backend service could not start: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            loadHMInterface();
            return;
        }

        new Thread(() -> {
            boolean ready = false;

            for (int i = 0; i < 30; i++) {
                try {
                    java.net.HttpURLConnection connection =
                        (java.net.HttpURLConnection)
                        new java.net.URL("http://127.0.0.1:8081/health")
                            .openConnection();

                    connection.setConnectTimeout(1000);
                    connection.setReadTimeout(1000);
                    connection.setRequestMethod("GET");

                    int status = connection.getResponseCode();
                    connection.disconnect();

                    if (status == 200) {
                        ready = true;
                        break;
                    }
                } catch (Exception ignored) {
                }

                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            final boolean backendReady = ready;

            runOnUiThread(() -> {
                if (backendReady) {
                    Toast.makeText(this,
                        "HM AI backend connected",
                        Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this,
                        "Backend not responding. Check app logs.",
                        Toast.LENGTH_LONG).show();
                }

                loadHMInterface();
            });
        }).start();
    }


    private void initializeNativeVoice() {
        hmTts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                hmTts.setLanguage(Locale.forLanguageTag("hi-IN"));
                hmTtsReady = true;

                String queued = hmPendingSpeech;
                String queuedLanguage = hmPendingLanguage;
                hmPendingSpeech = null;
                hmPendingLanguage = null;

                if (queued != null) {
                    speakNativeNow(queued, queuedLanguage);
                }

                hmTts.setOnUtteranceProgressListener(
                    new UtteranceProgressListener() {
                        @Override
                        public void onStart(String id) {}

                        @Override
                        public void onStop(String id, boolean interrupted) {
                            runOnUiThread(() -> {
                                if (webView != null) {
                                    webView.evaluateJavascript(
                                        "if(window.hmNativeSpeechDone)window.hmNativeSpeechDone();",
                                        null
                                    );
                                }
                            });
                        }

                        @Override
                        public void onDone(String id) {
                            runOnUiThread(() -> {
                                if (webView != null) {
                                    webView.evaluateJavascript(
                                        "if(window.hmNativeSpeechDone)window.hmNativeSpeechDone();",
                                        null
                                    );
                                }
                                if (hmListeningRequested) {
                                    hmSpeechHandler.postDelayed(() -> {
                                        if (hmListeningRequested && !isFinishing() && !hmSpeechActive) {
                                            startNativeRecognizerInternal();
                                        }
                                    }, 900);
                                }
                            });
                        }

                        @Override
                        public void onError(String id) {
                            runOnUiThread(() -> {
                                // Java alone restarts the mic, after errors too.
                                if (hmListeningRequested) {
                                    hmSpeechHandler.postDelayed(() -> {
                                        if (hmListeningRequested && !isFinishing() && !hmSpeechActive) {
                                            startNativeRecognizerInternal();
                                        }
                                    }, 900);
                                }
                                if (webView != null) {
                                    webView.evaluateJavascript(
                                        "if(window.hmNativeSpeechError)"
                                        + "window.hmNativeSpeechError();",
                                        null
                                    );
                                }
                            });
                        }
                    }
                );
            }
        });
    }

    private void speakNativeNow(String text, String language) {
        if (hmTts == null || !hmTtsReady || text == null) return;

        Locale locale = Locale.forLanguageTag(
            language == null ? "hi-IN" : language
        );

        int result = hmTts.setLanguage(locale);

        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED) {
            result = hmTts.setLanguage(Locale.US);
        }

        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED) {
            runOnUiThread(() -> {
                if (webView != null) {
                    webView.evaluateJavascript(
                        "if(window.hmNativeSpeechError)window.hmNativeSpeechError();",
                        null
                    );
                }
            });
            return;
        }

        hmTts.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "HM_AI_REPLY"
        );
    }


    // HM_NATIVE_SPEECH_INPUT_FIX_V2
    private boolean hmSpeechActive = false;
    private int hmSpeechRetryCount = 0;

    private boolean hmAskedCalls;

    @Override protected void onResume() {
        super.onResume();
        HMListenService.appVisible = true;
        if (android.os.Build.VERSION.SDK_INT >= 26 && !hmAskedCalls
                && checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS)
                        != PackageManager.PERMISSION_GRANTED) {
            hmAskedCalls = true;
            requestPermissions(new String[]{Manifest.permission.ANSWER_PHONE_CALLS}, 9911);
        }
        runVoiceJs("if(window.startRecognition)startRecognition()");
    }

    @Override protected void onPause() {
        HMListenService.appVisible = false;
        HMListenService.quietUntil = android.os.SystemClock.elapsedRealtime() + 15000;
        stopNativeListening();
        super.onPause();
    }

    private void startNativeListening(String language) {
        if (language != null && !language.trim().isEmpty()) {
            hmRecognitionLanguage = language.trim();
        }
        hmListeningRequested = true;
        runOnUiThread(this::startNativeRecognizerInternal);
    }

    private void startNativeRecognizerInternal() {
        if (!hmListeningRequested || isFinishing() || hmSpeechActive) return;

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            hmListeningRequested = false;
            runVoiceJs("window.hmNativeVoiceError('not-allowed')");
            return;
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            hmListeningRequested = false;
            runVoiceJs("window.hmNativeVoiceError('unavailable')");
            return;
        }

        try {
            if (hmSpeechRecognizer == null) {
                hmSpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
                hmSpeechRecognizer.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle p) {
                        runVoiceJs("window.hmNativeVoiceReady && window.hmNativeVoiceReady()");
                    }
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float v) {}
                    @Override public void onBufferReceived(byte[] b) {}
                    @Override public void onEndOfSpeech() {}

                    @Override public void onError(int error) {
                        hmSpeechActive = false;
                        runVoiceJs("window.hmNativeVoiceError(" +
                            org.json.JSONObject.quote(String.valueOf(error)) + ")");

                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            hmListeningRequested = false;
                        } else {
                            // Silence is normal: do not count it toward restart-limit.
                            if (error == SpeechRecognizer.ERROR_NO_MATCH
                                    || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                                hmSpeechRetryCount = 0;
                            }
                            queueNativeSpeechRestart();
                        }
                    }

                    @Override public void onResults(Bundle results) {
                        hmSpeechActive = false;
                        java.util.ArrayList<String> matches = results == null ? null :
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);

                        if (matches != null && !matches.isEmpty()
                                && android.os.SystemClock.elapsedRealtime() > HMNotificationService.muteUntil
                                && matches.get(0) != null
                                && !matches.get(0).trim().isEmpty()) {
                            hmSpeechRetryCount = 0;
                            if (HMNotificationService.heard(MainActivity.this, matches.get(0))) {
                                queueNativeSpeechRestart();
                                return;
                            }
                            String command = HMWake.filter(matches.get(0));
                            if (command == null) {
                                queueNativeSpeechRestart();
                            } else if (command.isEmpty()) {
                                runVoiceJs("speak('Yes Boss')");
                            } else {
                                runVoiceJs("window.hmNativeTranscript(" +
                                    org.json.JSONObject.quote(command) + ")");
                            }
                        } else {
                            queueNativeSpeechRestart();
                        }
                    }

                    @Override public void onPartialResults(Bundle b) {}
                    @Override public void onEvent(int e, Bundle b) {}
                });
            }

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, hmRecognitionLanguage);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, hmRecognitionLanguage);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());

            hmSpeechActive = true;
            hmSpeechRecognizer.startListening(intent);

        } catch (Exception e) {
            hmSpeechActive = false;
            runVoiceJs("window.hmNativeVoiceError(" +
                org.json.JSONObject.quote(e.getClass().getSimpleName()) + ")");
            queueNativeSpeechRestart();
        }
    }

    private void queueNativeSpeechRestart() {
        if (!hmListeningRequested || hmSpeechRestartQueued || isFinishing()) return;

        hmSpeechRetryCount++;
        if (hmSpeechRetryCount > 8) {
            hmListeningRequested = false;
            runVoiceJs("window.hmNativeVoiceError('restart-limit')");
            return;
        }

        hmSpeechRestartQueued = true;
        long delay = Math.min(1000L + hmSpeechRetryCount * 500L, 5000L);

        hmSpeechHandler.postDelayed(() -> {
            hmSpeechRestartQueued = false;
            if (hmListeningRequested && !isFinishing() && !hmSpeechActive) {
                try {
                    if (hmSpeechRecognizer != null) hmSpeechRecognizer.cancel();
                } catch (Exception ignored) {}
                startNativeRecognizerInternal();
            }
        }, delay);
    }

    private void stopNativeListening() {
        hmListeningRequested = false;
        hmSpeechRestartQueued = false;
        hmSpeechRetryCount = 0;
        hmSpeechHandler.removeCallbacksAndMessages(null);
        stopNativeRecognizerOnly();
    }

    private void stopNativeRecognizerOnly() {
        hmSpeechActive = false;
        try {
            if (hmSpeechRecognizer != null) {
                hmSpeechRecognizer.cancel();
                hmSpeechRecognizer.destroy();
                hmSpeechRecognizer = null;
            }
        } catch (Exception ignored) {
            hmSpeechRecognizer = null;
        }
    }

    private void runVoiceJs(String script) {
        runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript(script, null); });
    }

    private class HMVoiceBridge {
        @JavascriptInterface
        public void speak(String text, String language) {
            if (text == null || text.trim().isEmpty()) return;

            runOnUiThread(() -> {
                hmSpeechHandler.removeCallbacksAndMessages(null);
                hmSpeechRestartQueued = false;
                stopNativeRecognizerOnly();
                if (!hmTtsReady || hmTts == null) {
                    hmPendingSpeech = text;
                    hmPendingLanguage = language;
                    return;
                }

                speakNativeNow(text, language);
            });
        }

        @JavascriptInterface
        public void startListening(String language) { startNativeListening(language); }

        @android.webkit.JavascriptInterface
        public String callLog() {
            return getSharedPreferences("hm_log", MODE_PRIVATE).getString("log", "");
        }

        @android.webkit.JavascriptInterface
        public String status() {
            String notes = android.provider.Settings.Secure.getString(
                getContentResolver(), "enabled_notification_listeners");
            return "Mic permission=" + (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED)
                + ";Camera permission=" + (checkSelfPermission(Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED)
                + ";Accessibility=" + (HMAccessibilityService.getInstance() != null)
                + ";Notification access=" + (notes != null && notes.contains(getPackageName()));
        }

        @JavascriptInterface
        public void stopListening() { stopNativeListening(); }

        // HM_QUICK_ACTIONS_V1: opens phone apps; the user completes calls himself.
        @JavascriptInterface
        public void quick(String kind, String value, int a, int b) {
            runOnUiThread(() -> {
                try {
                    android.media.AudioManager am = (android.media.AudioManager)
                        getSystemService(AUDIO_SERVICE);
                    Intent i = null;
                    switch (kind) {
                        case "camera":
                            i = new Intent("android.media.action.STILL_IMAGE_CAMERA"); break;
                        case "dial":
                            i = new Intent(Intent.ACTION_DIAL,
                                android.net.Uri.parse("tel:" + android.net.Uri.encode(value))); break;
                        case "alarm":
                            i = new Intent("android.intent.action.SET_ALARM")
                                .putExtra("android.intent.extra.alarm.HOUR", a)
                                .putExtra("android.intent.extra.alarm.MINUTES", b); break;
                        case "timer":
                            i = new Intent("android.intent.action.SET_TIMER")
                                .putExtra("android.intent.extra.alarm.LENGTH", a); break;
                        case "url":
                            i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(value)); break;
                        case "volume":
                            am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                                a, android.media.AudioManager.FLAG_SHOW_UI); break;
                        case "media":
                            am.dispatchMediaKeyEvent(new android.view.KeyEvent(
                                android.view.KeyEvent.ACTION_DOWN, a));
                            am.dispatchMediaKeyEvent(new android.view.KeyEvent(
                                android.view.KeyEvent.ACTION_UP, a)); break;
                        default: break;
                    }
                    if (i != null) startActivity(i);
                } catch (Exception e) {
                    runVoiceJs("alert('Is phone par ye action nahi khula')");
                }
            });
        }

        // Opens the next missing permission; the user grants each one.
        @JavascriptInterface
        public void openSetup() {
            runOnUiThread(() -> {
                try {
                    String me = "package:" + getPackageName();
                    String enabled = android.provider.Settings.Secure.getString(
                        getContentResolver(), "enabled_accessibility_services");
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                                != PackageManager.PERMISSION_GRANTED
                            || checkSelfPermission(Manifest.permission.CAMERA)
                                != PackageManager.PERMISSION_GRANTED
                            || (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                                Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED)) {
                        startActivity(new Intent(
                            "android.settings.APPLICATION_DETAILS_SETTINGS",
                            android.net.Uri.parse(me)));
                    } else if (enabled == null
                            || !enabled.contains(getPackageName() + "/")) {
                        startActivity(new Intent(
                            "android.settings.ACCESSIBILITY_SETTINGS"));
                    } else if (!android.provider.Settings.canDrawOverlays(MainActivity.this)) {
                        startActivity(new Intent(
                            "android.settings.action.MANAGE_OVERLAY_PERMISSION",
                            android.net.Uri.parse(me)));
                    } else if (!android.provider.Settings.System.canWrite(MainActivity.this)) {
                        startActivity(new Intent(
                            "android.settings.action.MANAGE_WRITE_SETTINGS",
                            android.net.Uri.parse(me)));
                    } else {
                        startActivity(new Intent(
                            "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"));
                    }
                } catch (Exception e) {
                    runVoiceJs("alert('Settings screen nahi khuli')");
                }
            });
        }

        @JavascriptInterface
        public void startBackground() {
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) return;
                stopNativeListening();
                Intent i = new Intent(MainActivity.this, HMListenService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                else startService(i);
            });
        }

        @JavascriptInterface
        public void stopBackground() {
            stopService(new Intent(MainActivity.this, HMListenService.class));
        }

        @JavascriptInterface
        public boolean isReady() { return hmTtsReady; }
    }

    private void loadHMInterface() {
        assetLoader = new WebViewAssetLoader.Builder()
            .addPathHandler(
                "/assets/",
                new WebViewAssetLoader.AssetsPathHandler(this)
            )
            .build();

        webView = new WebView(this);
        webView.addJavascriptInterface(new HMVoiceBridge(), "HMNativeVoice");

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(
            WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        );

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView view,
                    android.webkit.WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(
                    request.getUrl()
                );
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean allowed = true;

                    for (String resource : request.getResources()) {
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                .equals(resource)) {
                            allowed &= checkSelfPermission(
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED;
                        } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE
                                .equals(resource)) {
                            allowed &= checkSelfPermission(
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED;
                        } else {
                            allowed = false;
                        }
                    }

                    if (allowed) {
                        request.grant(request.getResources());
                    } else {
                        request.deny();
                    }
                });
            }
        });

        setContentView(webView);
        webView.loadUrl(
            "https://appassets.androidplatform.net/assets/index.html"
        );
    }

    @Override
    protected void onDestroy() {
        stopNativeListening();
        if (hmTts != null) {
            hmTts.stop();
            hmTts.shutdown();
            hmTts = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
